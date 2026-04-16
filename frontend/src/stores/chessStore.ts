import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import type { Board, Piece, Position, Move } from '@/types/chess'
import { PieceType, PieceColor } from '@/types/chess'
import { CoordinateTransformer, ChessNotation } from '@/utils/coordinate'
import { logger } from '@/utils/logger'

export interface MoveWithNotation extends Move {
  notation: string // 标准记谱，如 "炮二平五"
}

interface PersistedMoveV2 {
  from: Position
  to: Position
  pieceType: PieceType
  pieceColor: PieceColor
  capturedType?: PieceType
  capturedColor?: PieceColor
  notation: string
}

interface PersistedStateV2 {
  schemaVersion: 2
  board: string
  logicalTurn: PieceColor
  logicalMoveHistory: PersistedMoveV2[]
  isCheck: boolean
  isCheckmate: boolean
  winner?: PieceColor
  gameOverReason?: 'checkmate' | 'stalemate'
  playerColor: PieceColor
  difficulty: number
}

const STORAGE_KEY = 'chessGameState'
const STORAGE_SCHEMA_VERSION = 2
const MAX_PERSISTED_MOVES = 120
const VALID_DIFFICULTIES = [5, 10, 30, 60]

const PIECE_TO_SYMBOL: Record<PieceType, string> = {
  [PieceType.KING]: 'k',
  [PieceType.ADVISOR]: 'a',
  [PieceType.ELEPHANT]: 'e',
  [PieceType.HORSE]: 'h',
  [PieceType.ROOK]: 'r',
  [PieceType.CANNON]: 'c',
  [PieceType.PAWN]: 'p'
}

const SYMBOL_TO_PIECE: Record<string, PieceType> = {
  k: PieceType.KING,
  a: PieceType.ADVISOR,
  e: PieceType.ELEPHANT,
  h: PieceType.HORSE,
  r: PieceType.ROOK,
  c: PieceType.CANNON,
  p: PieceType.PAWN
}

export const useChessStore = defineStore('chess', () => {
  // ============ 游戏配置 ============
  const playerColor = ref<PieceColor>(PieceColor.RED)
  const difficulty = ref<number>(5) // 难度对应秒数: 5, 10, 30, 60
  
  // 坐标转换器（根据玩家颜色自动转换）
  const transformer = computed(() => new CoordinateTransformer(playerColor.value))
  
  // AI相关
  const aiColor = computed(() => 
    playerColor.value === PieceColor.RED ? PieceColor.BLACK : PieceColor.RED
  )
  const aiSearchDepth = ref(0)
  const isAiThinking = ref(false)
  let activeAiRequestId = 0
  let activeAiAbortController: AbortController | null = null
  
  // ============ 逻辑层（始终固定：红方在下 row 7-9） ============
  // 内部使用逻辑坐标，红方始终在下方
  const logicalBoard = ref<Board>(createLogicalBoard())
  const logicalTurn = ref<PieceColor>(PieceColor.RED) // 红先
  const logicalMoveHistory = ref<MoveWithNotation[]>([])
  const logicalLastMove = ref<MoveWithNotation | null>(null)
  
  // 游戏状态
  const isCheck = ref(false)
  const isCheckmate = ref(false)
  const winner = ref<PieceColor | undefined>(undefined)
  const gameOverReason = ref<'checkmate' | 'stalemate' | undefined>(undefined)
  
  // ============ 视图层（对外暴露，已转换） ============
  
  /**
   * 视图棋盘：根据玩家颜色转换后的棋盘
   * 玩家视角始终看到自己在下方
   */
  const viewBoard = computed<Board>(() => {
    if (playerColor.value === PieceColor.RED) {
      return logicalBoard.value
    }
    
    // 执黑时翻转整个棋盘
    const view: Board = Array(10).fill(null).map(() => Array(9).fill(null))
    for (let row = 0; row < 10; row++) {
      for (let col = 0; col < 9; col++) {
        const piece = logicalBoard.value[row][col]
        if (piece) {
          const viewPos = transformer.value.toView(piece.position)
          view[viewPos.row][viewPos.col] = {
            ...piece,
            position: viewPos
          }
        }
      }
    }
    return view
  })
  
  /**
   * 当前回合（视图层显示）
   */
  const currentTurn = computed(() => logicalTurn.value)
  
  /**
   * 走法历史（视图层显示，包含标准记谱）
   */
  const moveHistory = computed(() => logicalMoveHistory.value)
  
  /**
   * 最后一步（视图层）
   */
  const lastMove = computed<MoveWithNotation | null>(() => {
    if (!logicalLastMove.value) return null
    
    const move = logicalLastMove.value
    if (playerColor.value === PieceColor.RED) {
      return move
    }
    
    // 执黑时转换坐标
    return {
      ...move,
      from: transformer.value.toView(move.from),
      to: transformer.value.toView(move.to),
      piece: {
        ...move.piece,
        position: transformer.value.toView(move.piece.position)
      },
      captured: move.captured ? {
        ...move.captured,
        position: transformer.value.toView(move.captured.position)
      } : undefined
    }
  })
  
  // 计算属性
  const isGameOver = computed(() => isCheckmate.value || winner.value !== undefined)
  
  // ============ 核心方法 ============
  
  /**
   * 创建逻辑棋盘（固定：红方在下 row 7-9，黑方在上 row 0-2）
   */
  function createLogicalBoard(): Board {
    const board: Board = Array(10).fill(null).map(() => Array(9).fill(null))
    
    // 红方（下方，row 7-9）- 固定不变
    const redPieces: Piece[] = [
      { type: PieceType.ROOK, color: PieceColor.RED, position: { row: 9, col: 0 } },
      { type: PieceType.HORSE, color: PieceColor.RED, position: { row: 9, col: 1 } },
      { type: PieceType.ELEPHANT, color: PieceColor.RED, position: { row: 9, col: 2 } },
      { type: PieceType.ADVISOR, color: PieceColor.RED, position: { row: 9, col: 3 } },
      { type: PieceType.KING, color: PieceColor.RED, position: { row: 9, col: 4 } },
      { type: PieceType.ADVISOR, color: PieceColor.RED, position: { row: 9, col: 5 } },
      { type: PieceType.ELEPHANT, color: PieceColor.RED, position: { row: 9, col: 6 } },
      { type: PieceType.HORSE, color: PieceColor.RED, position: { row: 9, col: 7 } },
      { type: PieceType.ROOK, color: PieceColor.RED, position: { row: 9, col: 8 } },
      { type: PieceType.CANNON, color: PieceColor.RED, position: { row: 7, col: 1 } },
      { type: PieceType.CANNON, color: PieceColor.RED, position: { row: 7, col: 7 } },
      { type: PieceType.PAWN, color: PieceColor.RED, position: { row: 6, col: 0 } },
      { type: PieceType.PAWN, color: PieceColor.RED, position: { row: 6, col: 2 } },
      { type: PieceType.PAWN, color: PieceColor.RED, position: { row: 6, col: 4 } },
      { type: PieceType.PAWN, color: PieceColor.RED, position: { row: 6, col: 6 } },
      { type: PieceType.PAWN, color: PieceColor.RED, position: { row: 6, col: 8 } }
    ]
    
    // 黑方（上方，row 0-2）- 固定不变
    const blackPieces: Piece[] = [
      { type: PieceType.ROOK, color: PieceColor.BLACK, position: { row: 0, col: 0 } },
      { type: PieceType.HORSE, color: PieceColor.BLACK, position: { row: 0, col: 1 } },
      { type: PieceType.ELEPHANT, color: PieceColor.BLACK, position: { row: 0, col: 2 } },
      { type: PieceType.ADVISOR, color: PieceColor.BLACK, position: { row: 0, col: 3 } },
      { type: PieceType.KING, color: PieceColor.BLACK, position: { row: 0, col: 4 } },
      { type: PieceType.ADVISOR, color: PieceColor.BLACK, position: { row: 0, col: 5 } },
      { type: PieceType.ELEPHANT, color: PieceColor.BLACK, position: { row: 0, col: 6 } },
      { type: PieceType.HORSE, color: PieceColor.BLACK, position: { row: 0, col: 7 } },
      { type: PieceType.ROOK, color: PieceColor.BLACK, position: { row: 0, col: 8 } },
      { type: PieceType.CANNON, color: PieceColor.BLACK, position: { row: 2, col: 1 } },
      { type: PieceType.CANNON, color: PieceColor.BLACK, position: { row: 2, col: 7 } },
      { type: PieceType.PAWN, color: PieceColor.BLACK, position: { row: 3, col: 0 } },
      { type: PieceType.PAWN, color: PieceColor.BLACK, position: { row: 3, col: 2 } },
      { type: PieceType.PAWN, color: PieceColor.BLACK, position: { row: 3, col: 4 } },
      { type: PieceType.PAWN, color: PieceColor.BLACK, position: { row: 3, col: 6 } },
      { type: PieceType.PAWN, color: PieceColor.BLACK, position: { row: 3, col: 8 } }
    ]
    
    // 放置棋子
    redPieces.forEach(piece => {
      board[piece.position.row][piece.position.col] = piece
    })
    blackPieces.forEach(piece => {
      board[piece.position.row][piece.position.col] = piece
    })
    
    return board
  }
  
  /**
   * 重置游戏
   */
  function resetGame() {
    cancelActiveAiRequest('重置游戏，取消AI请求')
    logicalBoard.value = createLogicalBoard()
    logicalTurn.value = PieceColor.RED
    logicalMoveHistory.value = []
    logicalLastMove.value = null
    isCheck.value = false
    isCheckmate.value = false
    winner.value = undefined
    gameOverReason.value = undefined
    aiSearchDepth.value = 0
    isAiThinking.value = false
    saveGameState()
  }
  
  /**
   * 设置玩家颜色
   */
  function setPlayerColor(color: PieceColor) {
    cancelActiveAiRequest('切换执子颜色，取消AI请求')
    playerColor.value = color
    // 强制重置思考状态，防止卡死
    isAiThinking.value = false
    aiSearchDepth.value = 0
    resetGame()
  }
  
  /**
   * 设置难度
   */
  function setDifficulty(seconds: number) {
    difficulty.value = seconds
    saveGameState()
  }
  
  // ============ 走棋逻辑 ============
  
  /**
   * 玩家移动棋子（传入视图坐标）
   * @param viewFrom 视图层起始位置
   * @param viewTo 视图层目标位置
   * @returns 是否移动成功
   */
  function movePiece(viewFrom: Position, viewTo: Position): boolean {
    // 转换为逻辑坐标处理
    const logicalFrom = transformer.value.toLogical(viewFrom)
    const logicalTo = transformer.value.toLogical(viewTo)
    
    return movePieceLogical(logicalFrom, logicalTo)
  }
  
  /**
   * 逻辑层移动棋子（内部使用逻辑坐标）
   */
  function movePieceLogical(from: Position, to: Position): boolean {
    const piece = logicalBoard.value[from.row][from.col]
    if (!piece) return false
    
    const captured = logicalBoard.value[to.row][to.col]
    
    // 生成标准记谱
    const notation = ChessNotation.toNotation(
      piece.type,
      piece.color,
      from,
      to
    )
    
    const move: MoveWithNotation = { 
      from, 
      to, 
      piece, 
      captured: captured || undefined,
      notation
    }
    
    // 检查是否吃掉了对方的将/帅 - 直接获胜
    if (captured && captured.type === PieceType.KING) {
      // 执行移动
      logicalBoard.value[to.row][to.col] = piece
      logicalBoard.value[from.row][from.col] = null
      piece.position = to
      
      // 记录历史
      logicalMoveHistory.value.push(move)
      logicalLastMove.value = move
      
      // 直接判定胜利
      winner.value = piece.color
      isCheckmate.value = true
      isCheck.value = false
      gameOverReason.value = 'checkmate'
      
      // 保存状态
      saveGameState()
      return true
    }
    
    // 模拟移动，检查是否会导致自己的将/帅被吃（非法走法）
    const originalPiece = logicalBoard.value[to.row][to.col]
    logicalBoard.value[to.row][to.col] = piece
    logicalBoard.value[from.row][from.col] = null
    const originalPosition = { ...piece.position }
    piece.position = to
    
    // 检查移动后自己的将/帅是否被将军
    const myKingInCheck = isInCheck(piece.color)
    
    if (myKingInCheck) {
      // 非法走法，恢复棋盘
      piece.position = originalPosition
      logicalBoard.value[from.row][from.col] = piece
      logicalBoard.value[to.row][to.col] = originalPiece
      return false
    }
    
    // 合法走法
    logicalMoveHistory.value.push(move)
    logicalLastMove.value = move
    
    // 切换回合
    logicalTurn.value = logicalTurn.value === PieceColor.RED ? PieceColor.BLACK : PieceColor.RED
    
    // 检查将军和绝杀
    checkGameStatus()
    
    // 保存状态
    saveGameState()
    
    return true
  }
  
  /**
   * 悔棋
   */
  function undoMove(): boolean {
    cancelActiveAiRequest('悔棋，取消AI请求')
    if (logicalMoveHistory.value.length === 0) return false
    
    const moveToUndo = logicalMoveHistory.value.pop()!
    
    // 恢复棋子位置（使用逻辑坐标）
    logicalBoard.value[moveToUndo.from.row][moveToUndo.from.col] = moveToUndo.piece
    moveToUndo.piece.position = moveToUndo.from
    
    // 恢复被吃棋子
    if (moveToUndo.captured) {
      logicalBoard.value[moveToUndo.to.row][moveToUndo.to.col] = moveToUndo.captured
    } else {
      logicalBoard.value[moveToUndo.to.row][moveToUndo.to.col] = null
    }
    
    // 切换回合
    logicalTurn.value = logicalTurn.value === PieceColor.RED ? PieceColor.BLACK : PieceColor.RED
    
    // 重置游戏结束状态
    if (winner.value !== undefined || isCheckmate.value) {
      winner.value = undefined
      isCheckmate.value = false
      isCheck.value = false
      gameOverReason.value = undefined
    }
    
    // 更新 lastMove
    logicalLastMove.value = logicalMoveHistory.value.length > 0 
      ? logicalMoveHistory.value[logicalMoveHistory.value.length - 1] 
      : null
    
    // 更新游戏状态
    checkGameStatus()
    saveGameState()
    
    return true
  }
  
  // ============ 游戏状态检查 ============
  
  function checkGameStatus() {
    // 先检查双方的将/帅是否存在
    let redKingExists = false
    let blackKingExists = false
    
    for (let row = 0; row < 10; row++) {
      for (let col = 0; col < 9; col++) {
        const piece = logicalBoard.value[row][col]
        if (piece && piece.type === PieceType.KING) {
          if (piece.color === PieceColor.RED) {
            redKingExists = true
          } else {
            blackKingExists = true
          }
        }
      }
    }
    
    // 如果某一方的将/帅不存在，游戏结束
    if (!redKingExists) {
      winner.value = PieceColor.BLACK
      isCheckmate.value = true
      isCheck.value = false
      gameOverReason.value = 'checkmate'
      return
    }
    
    if (!blackKingExists) {
      winner.value = PieceColor.RED
      isCheckmate.value = true
      isCheck.value = false
      gameOverReason.value = 'checkmate'
      return
    }
    
    // 检查是否将军
    isCheck.value = isInCheck(logicalTurn.value)
    
    const hasLegalMoves = getAllLegalMovesForColor(logicalTurn.value).length > 0
    if (!hasLegalMoves) {
      winner.value = logicalTurn.value === PieceColor.RED ? PieceColor.BLACK : PieceColor.RED
      isCheckmate.value = isCheck.value
      gameOverReason.value = isCheck.value ? 'checkmate' : 'stalemate'
      return
    }

    isCheckmate.value = false
    winner.value = undefined
    gameOverReason.value = undefined
  }
  
  /**
   * 检查是否将军（使用逻辑坐标）
   */
  function isInCheck(color: PieceColor): boolean {
    // 找到将/帅位置
    let kingPosition: Position | null = null
    for (let row = 0; row < 10; row++) {
      for (let col = 0; col < 9; col++) {
        const piece = logicalBoard.value[row][col]
        if (piece && piece.type === PieceType.KING && piece.color === color) {
          kingPosition = { row, col }
          break
        }
      }
      if (kingPosition) break
    }
    
    if (!kingPosition) return false

    if (isFacingOpponentKing(kingPosition, color)) {
      return true
    }
    
    // 检查对方棋子是否能攻击到将/帅
    const opponentColor = color === PieceColor.RED ? PieceColor.BLACK : PieceColor.RED
    for (let row = 0; row < 10; row++) {
      for (let col = 0; col < 9; col++) {
        const piece = logicalBoard.value[row][col]
        if (piece && piece.color === opponentColor) {
          if (canAttack(piece, kingPosition)) {
            return true
          }
        }
      }
    }
    
    return false
  }
  
  /**
   * 检查棋子是否能攻击目标位置
   */
  function canAttack(piece: Piece, target: Position): boolean {
    if (piece.type === PieceType.KING) {
      if (piece.position.col === target.col) {
        const step = piece.position.row < target.row ? 1 : -1
        let currentRow = piece.position.row + step
        while (currentRow !== target.row) {
          if (logicalBoard.value[currentRow][target.col]) {
            return false
          }
          currentRow += step
        }
        return true
      }
    }

    const moves = getValidMovesLogical(piece)
    return moves.some(move => move.row === target.row && move.col === target.col)
  }

  function isFacingOpponentKing(kingPosition: Position, color: PieceColor): boolean {
    const opponentColor = color === PieceColor.RED ? PieceColor.BLACK : PieceColor.RED
    let opponentKingPosition: Position | null = null

    for (let row = 0; row < 10; row++) {
      for (let col = 0; col < 9; col++) {
        const piece = logicalBoard.value[row][col]
        if (piece && piece.type === PieceType.KING && piece.color === opponentColor) {
          opponentKingPosition = { row, col }
          break
        }
      }
      if (opponentKingPosition) break
    }

    if (!opponentKingPosition || opponentKingPosition.col !== kingPosition.col) {
      return false
    }

    const startRow = Math.min(kingPosition.row, opponentKingPosition.row) + 1
    const endRow = Math.max(kingPosition.row, opponentKingPosition.row)

    for (let row = startRow; row < endRow; row++) {
      if (logicalBoard.value[row][kingPosition.col]) {
        return false
      }
    }

    return true
  }
  
  /**
   * 获取有效移动（对外暴露，传入视图坐标棋子）
   */
  function getValidMoves(piece: Piece): Position[] {
    // 先找到逻辑层对应的棋子
    const logicalPos = transformer.value.toLogical(piece.position)
    const logicalPiece = logicalBoard.value[logicalPos.row][logicalPos.col]
    
    if (!logicalPiece) return []
    
    // 获取逻辑层的合法走法
    const logicalMoves = getValidMovesLogical(logicalPiece)
    
    // 转换为视图坐标
    return transformer.value.toViewArray(logicalMoves)
  }
  
  /**
   * 获取有效移动（内部使用逻辑坐标）
   */
  function getValidMovesLogical(piece: Piece): Position[] {
    const moves: Position[] = []
    const { row, col } = piece.position
    
    switch (piece.type) {
      case PieceType.KING:
        // 将/帅只能在九宫格内移动
        const isInUpperPalace = row <= 2
        const kingPalaceStart = isInUpperPalace ? 0 : 7
        const kingPalaceEnd = isInUpperPalace ? 2 : 9
        if (row - 1 >= kingPalaceStart && isEmptyOrEnemy(row - 1, col, piece.color)) {
          moves.push({ row: row - 1, col })
        }
        if (row + 1 <= kingPalaceEnd && isEmptyOrEnemy(row + 1, col, piece.color)) {
          moves.push({ row: row + 1, col })
        }
        if (col - 1 >= 3 && isEmptyOrEnemy(row, col - 1, piece.color)) {
          moves.push({ row, col: col - 1 })
        }
        if (col + 1 <= 5 && isEmptyOrEnemy(row, col + 1, piece.color)) {
          moves.push({ row, col: col + 1 })
        }
        break
        
      case PieceType.ADVISOR:
        // 士只能斜走一格
        const advisorInUpperPalace = row <= 2
        const advisorPalaceStart = advisorInUpperPalace ? 0 : 7
        const advisorPalaceEnd = advisorInUpperPalace ? 2 : 9
        const advisorMoves = [
          { row: row - 1, col: col - 1 },
          { row: row - 1, col: col + 1 },
          { row: row + 1, col: col - 1 },
          { row: row + 1, col: col + 1 }
        ]
        advisorMoves.forEach(move => {
          if (move.row >= advisorPalaceStart && move.row <= advisorPalaceEnd &&
              move.col >= 3 && move.col <= 5 &&
              isEmptyOrEnemy(move.row, move.col, piece.color)) {
            moves.push(move)
          }
        })
        break
        
      case PieceType.ELEPHANT:
        // 象走田字，不能过河
        const elephantInUpperHalf = row <= 4
        const elephantMoves = [
          { row: row - 2, col: col - 2, blockRow: row - 1, blockCol: col - 1 },
          { row: row - 2, col: col + 2, blockRow: row - 1, blockCol: col + 1 },
          { row: row + 2, col: col - 2, blockRow: row + 1, blockCol: col - 1 },
          { row: row + 2, col: col + 2, blockRow: row + 1, blockCol: col + 1 }
        ]
        elephantMoves.forEach(move => {
          if (move.row >= 0 && move.row <= 9 && move.col >= 0 && move.col <= 8) {
            // 检查象眼是否被堵
            if (!logicalBoard.value[move.blockRow][move.blockCol]) {
              // 检查是否过河
              if (elephantInUpperHalf && move.row <= 4) {
                if (isEmptyOrEnemy(move.row, move.col, piece.color)) {
                  moves.push({ row: move.row, col: move.col })
                }
              } else if (!elephantInUpperHalf && move.row >= 5) {
                if (isEmptyOrEnemy(move.row, move.col, piece.color)) {
                  moves.push({ row: move.row, col: move.col })
                }
              }
            }
          }
        })
        break
        
      case PieceType.HORSE:
        // 马走日，检查蹩马腿
        const horseMoves = [
          { row: row - 2, col: col - 1, blockRow: row - 1, blockCol: col },
          { row: row - 2, col: col + 1, blockRow: row - 1, blockCol: col },
          { row: row - 1, col: col - 2, blockRow: row, blockCol: col - 1 },
          { row: row - 1, col: col + 2, blockRow: row, blockCol: col + 1 },
          { row: row + 1, col: col - 2, blockRow: row, blockCol: col - 1 },
          { row: row + 1, col: col + 2, blockRow: row, blockCol: col + 1 },
          { row: row + 2, col: col - 1, blockRow: row + 1, blockCol: col },
          { row: row + 2, col: col + 1, blockRow: row + 1, blockCol: col }
        ]
        horseMoves.forEach(move => {
          if (move.row >= 0 && move.row <= 9 && move.col >= 0 && move.col <= 8) {
            // 检查马腿是否被蹩
            if (!logicalBoard.value[move.blockRow][move.blockCol]) {
              if (isEmptyOrEnemy(move.row, move.col, piece.color)) {
                moves.push({ row: move.row, col: move.col })
              }
            }
          }
        })
        break
        
      case PieceType.ROOK:
        // 车走直线
        const rookDirections = [
          { rowDir: -1, colDir: 0 },
          { rowDir: 1, colDir: 0 },
          { rowDir: 0, colDir: -1 },
          { rowDir: 0, colDir: 1 }
        ]
        rookDirections.forEach(dir => {
          let newRow = row + dir.rowDir
          let newCol = col + dir.colDir
          while (newRow >= 0 && newRow <= 9 && newCol >= 0 && newCol <= 8) {
            if (logicalBoard.value[newRow][newCol]) {
              if (logicalBoard.value[newRow][newCol]!.color !== piece.color) {
                moves.push({ row: newRow, col: newCol })
              }
              break
            }
            moves.push({ row: newRow, col: newCol })
            newRow += dir.rowDir
            newCol += dir.colDir
          }
        })
        break
        
      case PieceType.CANNON:
        // 炮走直线，隔子吃子
        const cannonDirections = [
          { rowDir: -1, colDir: 0 },
          { rowDir: 1, colDir: 0 },
          { rowDir: 0, colDir: -1 },
          { rowDir: 0, colDir: 1 }
        ]
        cannonDirections.forEach(dir => {
          let newRow = row + dir.rowDir
          let newCol = col + dir.colDir
          let hasJumped = false
          while (newRow >= 0 && newRow <= 9 && newCol >= 0 && newCol <= 8) {
            const targetPiece = logicalBoard.value[newRow][newCol]
            if (!hasJumped) {
              if (!targetPiece) {
                moves.push({ row: newRow, col: newCol })
              } else {
                hasJumped = true
              }
            } else {
              if (targetPiece) {
                if (targetPiece.color !== piece.color) {
                  moves.push({ row: newRow, col: newCol })
                }
                break
              }
            }
            newRow += dir.rowDir
            newCol += dir.colDir
          }
        })
        break
        
      case PieceType.PAWN:
        // 逻辑坐标固定为黑上红下：
        // - 红兵向前走时 row 减小，过河后（row <= 4）才能横走
        // - 黑卒向前走时 row 增大，过河后（row >= 5）才能横走
        const hasCrossedRiver = piece.color === PieceColor.RED
          ? row <= 4
          : row >= 5
        
        if (piece.color === PieceColor.RED) {
          // 红方兵向前是向上(row-1)
          if (row - 1 >= 0 && isEmptyOrEnemy(row - 1, col, piece.color)) {
            moves.push({ row: row - 1, col })
          }
        } else {
          // 黑方卒向前是向下(row+1)
          if (row + 1 <= 9 && isEmptyOrEnemy(row + 1, col, piece.color)) {
            moves.push({ row: row + 1, col })
          }
        }
        
        // 左右移动：过河后才能
        if (hasCrossedRiver) {
          if (col - 1 >= 0 && isEmptyOrEnemy(row, col - 1, piece.color)) {
            moves.push({ row, col: col - 1 })
          }
          if (col + 1 <= 8 && isEmptyOrEnemy(row, col + 1, piece.color)) {
            moves.push({ row, col: col + 1 })
          }
        }
        break
    }
    
    return moves
  }
  
  // 检查位置是否为空或是敌方棋子
  function isEmptyOrEnemy(row: number, col: number, color: PieceColor): boolean {
    const target = logicalBoard.value[row][col]
    return !target || target.color !== color
  }
  
  function getAllLegalMovesForColor(color: PieceColor): Array<{ from: Position; to: Position }> {
    const legalMoves: Array<{ from: Position; to: Position }> = []

    for (let row = 0; row < 10; row++) {
      for (let col = 0; col < 9; col++) {
        const piece = logicalBoard.value[row][col]
        if (!piece || piece.color !== color) continue

        const moves = getValidMovesLogical(piece)
        for (const move of moves) {
          const originalPiece = logicalBoard.value[move.row][move.col]
          const originalPosition = { ...piece.position }

          logicalBoard.value[move.row][move.col] = piece
          logicalBoard.value[row][col] = null
          piece.position = move

          const isLegal = !isInCheck(color)

          piece.position = originalPosition
          logicalBoard.value[row][col] = piece
          logicalBoard.value[move.row][move.col] = originalPiece

          if (isLegal) {
            legalMoves.push({
              from: { row, col },
              to: { row: move.row, col: move.col }
            })
          }
        }
      }
    }

    return legalMoves
  }

  function makeFallbackAiMove(): boolean {
    const legalMoves = getAllLegalMovesForColor(aiColor.value)
    if (legalMoves.length === 0) {
      return false
    }

    // 优先选择吃子着法，避免应将时明显发呆。
    const captureMove = legalMoves.find(({ to }) => logicalBoard.value[to.row][to.col] !== null)
    const selectedMove = captureMove || legalMoves[0]

    aiSearchDepth.value = 0
    return movePieceLogical(selectedMove.from, selectedMove.to)
  }
  
  // ============ 持久化 ============

  function pieceToSymbol(piece: Piece): string {
    const base = PIECE_TO_SYMBOL[piece.type]
    return piece.color === PieceColor.RED ? base : base.toUpperCase()
  }

  function symbolToPiece(symbol: string, row: number, col: number): Piece | null {
    const lower = symbol.toLowerCase()
    const type = SYMBOL_TO_PIECE[lower]
    if (!type) {
      return null
    }

    const color = symbol === lower ? PieceColor.RED : PieceColor.BLACK
    return {
      type,
      color,
      position: { row, col }
    }
  }

  function encodeBoard(board: Board): string {
    const rows: string[] = []
    for (let row = 0; row < 10; row++) {
      let serializedRow = ''
      let emptyCount = 0
      for (let col = 0; col < 9; col++) {
        const piece = board[row][col]
        if (!piece) {
          emptyCount++
          continue
        }
        if (emptyCount > 0) {
          serializedRow += String(emptyCount)
          emptyCount = 0
        }
        serializedRow += pieceToSymbol(piece)
      }
      if (emptyCount > 0) {
        serializedRow += String(emptyCount)
      }
      rows.push(serializedRow)
    }
    return rows.join('/')
  }

  function decodeBoard(encoded: string): Board | null {
    const rows = encoded.split('/')
    if (rows.length !== 10) {
      return null
    }

    const board: Board = Array(10).fill(null).map(() => Array(9).fill(null))
    for (let row = 0; row < 10; row++) {
      const rowText = rows[row]
      let col = 0
      for (const char of rowText) {
        if (/^[1-9]$/.test(char)) {
          col += Number(char)
          continue
        }

        const piece = symbolToPiece(char, row, col)
        if (!piece || col > 8) {
          return null
        }

        board[row][col] = piece
        col++
      }

      if (col !== 9) {
        return null
      }
    }

    return board
  }

  function toPersistedMove(move: MoveWithNotation): PersistedMoveV2 {
    return {
      from: move.from,
      to: move.to,
      pieceType: move.piece.type,
      pieceColor: move.piece.color,
      capturedType: move.captured?.type,
      capturedColor: move.captured?.color,
      notation: move.notation
    }
  }

  function fromPersistedMove(move: PersistedMoveV2): MoveWithNotation {
    const piece: Piece = {
      type: move.pieceType,
      color: move.pieceColor,
      position: { ...move.to }
    }

    const captured = move.capturedType && move.capturedColor
      ? {
          type: move.capturedType,
          color: move.capturedColor,
          position: { ...move.to }
        }
      : undefined

    return {
      from: { ...move.from },
      to: { ...move.to },
      piece,
      captured,
      notation: move.notation
    }
  }

  function normalizeDifficulty(value: unknown): number {
    if (typeof value === 'number' && VALID_DIFFICULTIES.includes(value)) {
      return value
    }
    return 5
  }

  function migrateLegacyState(legacyState: any): PersistedStateV2 | null {
    if (!legacyState || !legacyState.logicalBoard) {
      return null
    }

    const normalizedHistory = Array.isArray(legacyState.logicalMoveHistory)
      ? legacyState.logicalMoveHistory.slice(-MAX_PERSISTED_MOVES).map((move: any) => toPersistedMove(move))
      : []

    return {
      schemaVersion: STORAGE_SCHEMA_VERSION,
      board: encodeBoard(legacyState.logicalBoard),
      logicalTurn: legacyState.logicalTurn || PieceColor.RED,
      logicalMoveHistory: normalizedHistory,
      isCheck: Boolean(legacyState.isCheck),
      isCheckmate: Boolean(legacyState.isCheckmate),
      winner: legacyState.winner,
      gameOverReason: legacyState.gameOverReason,
      playerColor: legacyState.playerColor || PieceColor.RED,
      difficulty: normalizeDifficulty(legacyState.difficulty)
    }
  }

  function cancelActiveAiRequest(reason: string) {
    if (activeAiAbortController) {
      activeAiAbortController.abort()
      activeAiAbortController = null
      logger.debug('取消AI请求', { reason })
    }
    isAiThinking.value = false
  }
  
  function saveGameState() {
    const state: PersistedStateV2 = {
      schemaVersion: STORAGE_SCHEMA_VERSION,
      board: encodeBoard(logicalBoard.value),
      logicalTurn: logicalTurn.value,
      logicalMoveHistory: logicalMoveHistory.value
        .slice(-MAX_PERSISTED_MOVES)
        .map(toPersistedMove),
      isCheck: isCheck.value,
      isCheckmate: isCheckmate.value,
      winner: winner.value,
      gameOverReason: gameOverReason.value,
      playerColor: playerColor.value,
      difficulty: normalizeDifficulty(difficulty.value)
    }

    localStorage.setItem(STORAGE_KEY, JSON.stringify(state))
  }
  
  function loadGameState() {
    const saved = localStorage.getItem(STORAGE_KEY)
    if (saved) {
      try {
        const rawState = JSON.parse(saved)
        const state: PersistedStateV2 | null = rawState?.schemaVersion === STORAGE_SCHEMA_VERSION
          ? rawState
          : migrateLegacyState(rawState)

        if (!state) {
          throw new Error('无法解析存档')
        }

        const decodedBoard = decodeBoard(state.board)
        if (!decodedBoard) {
          throw new Error('棋盘解码失败')
        }

        logicalBoard.value = decodedBoard
        logicalTurn.value = state.logicalTurn
        logicalMoveHistory.value = (state.logicalMoveHistory || [])
          .slice(-MAX_PERSISTED_MOVES)
          .map(fromPersistedMove)
        logicalLastMove.value = logicalMoveHistory.value.length > 0 
          ? logicalMoveHistory.value[logicalMoveHistory.value.length - 1] 
          : null
        isCheck.value = state.isCheck
        isCheckmate.value = state.isCheckmate
        winner.value = state.winner
        gameOverReason.value = state.gameOverReason
        playerColor.value = state.playerColor || PieceColor.RED
        difficulty.value = normalizeDifficulty(state.difficulty)

        if (rawState?.schemaVersion !== STORAGE_SCHEMA_VERSION) {
          saveGameState()
        }
      } catch (e) {
        logger.error('加载棋局存档失败', e)
        resetGame()
      }
    }
  }
  
  // ============ AI 通信 ============
  
  /**
   * AI移动 - 调用后端API
   * 注意：后端坐标系与前端逻辑层相反
   * - 后端：row0=底部(红方), row9=顶部(黑方)
   * - 前端逻辑层：row0=顶部(黑方), row9=底部(红方)
   */
  async function makeAiMove() {
    if (isAiThinking.value && activeAiAbortController) {
      cancelActiveAiRequest('收到新的AI请求，取消旧请求')
    }

    // 防御性检查：如果游戏结束或不是AI回合，重置状态并返回
    if (isGameOver.value || logicalTurn.value !== aiColor.value) {
      logger.warn('AI移动取消: 游戏结束或非AI回合', {
        isGameOver: isGameOver.value,
        logicalTurn: logicalTurn.value,
        aiColor: aiColor.value
      })
      return
    }
    
    isAiThinking.value = true
    aiSearchDepth.value = 0
    const requestId = ++activeAiRequestId
    const controller = new AbortController()
    activeAiAbortController = controller
    const timeoutMs = difficulty.value * 1000 + 1500
    let isTimedOut = false
    const timeoutId = window.setTimeout(() => {
      isTimedOut = true
      controller.abort()
    }, timeoutMs)
    
    try {
      // 将逻辑棋盘转换为一维数组（发送给后端的格式）
      // 后端会将接收到的行坐标翻转：backendRow = 9 - frontendRow
      // 所以我们直接发送逻辑坐标即可，后端会自动处理
      const board1D: number[] = new Array(256).fill(0)
      for (let row = 0; row < 10; row++) {
        for (let col = 0; col < 9; col++) {
          // 使用简单的行优先索引（无偏移）
          const pos = row * 16 + col
          const piece = logicalBoard.value[row][col]
          if (piece) {
            let code: number
            switch (piece.type) {
              case PieceType.KING: code = 1; break
              case PieceType.ADVISOR: code = 2; break
              case PieceType.ELEPHANT: code = 3; break
              case PieceType.HORSE: code = 4; break
              case PieceType.ROOK: code = 5; break
              case PieceType.CANNON: code = 6; break
              case PieceType.PAWN: code = 7; break
              default: code = 0
            }
            if (piece.color === PieceColor.BLACK) {
              code |= 0x08
            }
            board1D[pos] = code
          }
        }
      }
      
      // 设置边界哨兵（标记棋盘外的位置）
      for (let row = 0; row < 10; row++) {
        for (let col = 9; col < 16; col++) {
          board1D[row * 16 + col] = 0xFF
        }
      }
      for (let row = 10; row < 16; row++) {
        for (let col = 0; col < 16; col++) {
          board1D[row * 16 + col] = 0xFF
        }
      }
      
      const serializedMoveHistory = logicalMoveHistory.value.map(move => ({
        fromRow: move.from.row,
        fromCol: move.from.col,
        toRow: move.to.row,
        toCol: move.to.col
      }))

      const requestBody = {
        aiColor: aiColor.value,
        difficulty: difficulty.value,
        board: board1D,
        moveHistory: serializedMoveHistory
      }
      
      logger.debug('AI请求', { aiColor: aiColor.value, difficulty: difficulty.value, requestId })
      
      const response = await fetch('/api/chess/ai-move', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json'
        },
        body: JSON.stringify(requestBody),
        signal: controller.signal
      })
      
      const data = await response.json()
      logger.debug('AI响应', { requestId, data })

      // 旧请求返回时直接丢弃，避免 AI 连续行动。
      if (requestId !== activeAiRequestId) {
        return
      }

      if (isGameOver.value || logicalTurn.value !== aiColor.value) {
        return
      }

      if (data.success && data.move) {
        const move = data.move
        
        // 验证坐标有效性
        if (typeof move.fromRow !== 'number' || typeof move.fromCol !== 'number' ||
            typeof move.toRow !== 'number' || typeof move.toCol !== 'number') {
          logger.error('AI返回的坐标无效', move)
          return
        }

        aiSearchDepth.value = data.depth || 0
        
        // 后端返回的坐标是"后端坐标"（row0=红方底部）
        // 需要转换为"前端逻辑坐标"（row0=黑方顶部）
        const fromRow = 9 - move.fromRow
        const fromCol = move.fromCol
        const toRow = 9 - move.toRow
        const toCol = move.toCol
        
        logger.debug('AI移动坐标转换', {
          backend: `(${move.fromRow},${move.fromCol})->(${move.toRow},${move.toCol})`,
          frontend: `(${fromRow},${fromCol})->(${toRow},${toCol})`
        })
        
        const moved = movePieceLogical(
          { row: fromRow, col: fromCol }, 
          { row: toRow, col: toCol }
        )

        if (!moved) {
          logger.warn('AI返回了非法走法，使用前端兜底合法走法')
          if (!makeFallbackAiMove()) {
            logger.error('AI兜底走法失败：当前无合法走法')
          }
        }
      } else {
        logger.error('AI move failed', data.message || '未知错误')

        if (data.endgame) {
          winner.value = aiColor.value === PieceColor.RED ? PieceColor.BLACK : PieceColor.RED
          isCheck.value = data.endgameType === 'checkmate'
          isCheckmate.value = data.endgameType === 'checkmate'
          gameOverReason.value = data.endgameType === 'stalemate' ? 'stalemate' : 'checkmate'
          saveGameState()
          return
        }

        if (!makeFallbackAiMove()) {
          logger.error('AI请求失败后兜底走法失败：当前无合法走法')
        }
      }
    } catch (error) {
      const aborted = error instanceof DOMException && error.name === 'AbortError'
      if (aborted) {
        if (isTimedOut) {
          logger.warn('AI请求超时，使用前端兜底合法走法', { timeoutMs, requestId })
          if (requestId === activeAiRequestId && !isGameOver.value && logicalTurn.value === aiColor.value && !makeFallbackAiMove()) {
            logger.error('AI超时后兜底走法失败：当前无合法走法')
          }
        } else {
          logger.debug('AI请求被主动取消', { requestId })
        }
      } else {
        logger.error('调用AI API失败', error)
        if (requestId === activeAiRequestId && !isGameOver.value && logicalTurn.value === aiColor.value && !makeFallbackAiMove()) {
          logger.error('AI接口异常后兜底走法失败：当前无合法走法')
        }
      }
    } finally {
      window.clearTimeout(timeoutId)
      if (requestId === activeAiRequestId) {
        isAiThinking.value = false
      }
      if (activeAiAbortController === controller) {
        activeAiAbortController = null
      }
    }
  }
  
  return {
    // 视图层状态（对外暴露）
    board: viewBoard,
    currentTurn,
    moveHistory,
    lastMove,
    isCheck,
    isCheckmate,
    winner,
    gameOverReason,
    aiColor,
    difficulty,
    aiSearchDepth,
    isAiThinking,
    playerColor,
    isGameOver,
    transformer,
    
    // 方法
    resetGame,
    movePiece,
    undoMove,
    getValidMoves,
    loadGameState,
    setPlayerColor,
    setDifficulty,
    makeAiMove
  }
})
