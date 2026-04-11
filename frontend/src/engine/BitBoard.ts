import { 
  ROOK_RAYS, HORSE_MOVES, ELEPHANT_MOVES, 
  ADVISOR_MOVES, KING_MOVES, PAWN_MOVES, ZOBRIST_KEYS,
  BOARD_CONFIG, PieceCode
} from './MoveTables'
import { PieceColor } from '@/types/chess'

/**
 * 一维棋盘实现（BitBoard）
 * 
 * 布局：16x16数组，中心9x10为有效区域
 * - 有效区域索引：0x11 (17) 到 0x99 (153)
 * - 边界：哨兵值 SENTINEL (0xFF)
 */
export class BitBoard {
  private board: Int8Array
  private redKingPos: number = -1
  private blackKingPos: number = -1
  private zobristHash: bigint = BigInt(0)

  constructor() {
    this.board = new Int8Array(256)
    this.initializeBoard()
  }

  /**
   * 从二维棋盘数据初始化
   */
  static from2DBoard(board2d: (number | null)[][]): BitBoard {
    const bb = new BitBoard()
    
    for (let row = 0; row < 10; row++) {
      for (let col = 0; col < 9; col++) {
        const pos = BitBoard.pos(row, col)
        const piece = board2d[row][col]
        bb.board[pos] = piece !== null ? piece : PieceCode.EMPTY
        
        // 缓存王的位置
        if (bb.board[pos] === PieceCode.KING_RED) {
          bb.redKingPos = pos
        } else if (bb.board[pos] === PieceCode.KING_BLACK) {
          bb.blackKingPos = pos
        }
      }
    }
    
    bb.computeZobristHash()
    return bb
  }

  /**
   * 坐标转换：二维 → 一维
   */
  static pos(row: number, col: number): number {
    return (row + 1) * 16 + (col + 1)
  }

  /**
   * 坐标转换：一维 → 二维row
   */
  static row(pos: number): number {
    return Math.floor(pos / 16) - 1
  }

  /**
   * 坐标转换：一维 → 二维col
   */
  static col(pos: number): number {
    return (pos % 16) - 1
  }

  /**
   * 判断是否为红方棋子
   */
  static isRed(piece: number): boolean {
    return piece !== 0 && (piece & 0x08) === 0
  }

  /**
   * 判断是否为黑方棋子
   */
  static isBlack(piece: number): boolean {
    return (piece & 0x08) !== 0
  }

  /**
   * 获取棋子类型
   */
  static getType(piece: number): number {
    return piece & 0x07
  }

  /**
   * 获取棋子颜色
   */
  static getColor(piece: number): PieceColor {
    return BitBoard.isRed(piece) ? PieceColor.RED : PieceColor.BLACK
  }

  /**
   * 初始化棋盘（标准开局）
   */
  private initializeBoard(): void {
    // 初始化边界哨兵
    for (let i = 0; i < 256; i++) {
      const row = Math.floor(i / 16)
      const col = i % 16
      if (row === 0 || row === 11 || col === 0 || col === 10) {
        this.board[i] = BOARD_CONFIG.SENTINEL
      } else {
        this.board[i] = PieceCode.EMPTY
      }
    }

    // 放置红方棋子（下方，row 6-9）
    this.placePiece(9, 0, PieceCode.ROOK_RED)
    this.placePiece(9, 1, PieceCode.HORSE_RED)
    this.placePiece(9, 2, PieceCode.ELEPHANT_RED)
    this.placePiece(9, 3, PieceCode.ADVISOR_RED)
    this.placePiece(9, 4, PieceCode.KING_RED)
    this.redKingPos = BitBoard.pos(9, 4)
    this.placePiece(9, 5, PieceCode.ADVISOR_RED)
    this.placePiece(9, 6, PieceCode.ELEPHANT_RED)
    this.placePiece(9, 7, PieceCode.HORSE_RED)
    this.placePiece(9, 8, PieceCode.ROOK_RED)
    this.placePiece(7, 1, PieceCode.CANNON_RED)
    this.placePiece(7, 7, PieceCode.CANNON_RED)
    this.placePiece(6, 0, PieceCode.PAWN_RED)
    this.placePiece(6, 2, PieceCode.PAWN_RED)
    this.placePiece(6, 4, PieceCode.PAWN_RED)
    this.placePiece(6, 6, PieceCode.PAWN_RED)
    this.placePiece(6, 8, PieceCode.PAWN_RED)

    // 放置黑方棋子（上方，row 0-3）
    this.placePiece(0, 0, PieceCode.ROOK_BLACK)
    this.placePiece(0, 1, PieceCode.HORSE_BLACK)
    this.placePiece(0, 2, PieceCode.ELEPHANT_BLACK)
    this.placePiece(0, 3, PieceCode.ADVISOR_BLACK)
    this.placePiece(0, 4, PieceCode.KING_BLACK)
    this.blackKingPos = BitBoard.pos(0, 4)
    this.placePiece(0, 5, PieceCode.ADVISOR_BLACK)
    this.placePiece(0, 6, PieceCode.ELEPHANT_BLACK)
    this.placePiece(0, 7, PieceCode.HORSE_BLACK)
    this.placePiece(0, 8, PieceCode.ROOK_BLACK)
    this.placePiece(2, 1, PieceCode.CANNON_BLACK)
    this.placePiece(2, 7, PieceCode.CANNON_BLACK)
    this.placePiece(3, 0, PieceCode.PAWN_BLACK)
    this.placePiece(3, 2, PieceCode.PAWN_BLACK)
    this.placePiece(3, 4, PieceCode.PAWN_BLACK)
    this.placePiece(3, 6, PieceCode.PAWN_BLACK)
    this.placePiece(3, 8, PieceCode.PAWN_BLACK)

    this.computeZobristHash()
  }

  private placePiece(row: number, col: number, piece: number): void {
    this.board[BitBoard.pos(row, col)] = piece
  }

  /**
   * 获取指定位置的棋子
   */
  getPiece(pos: number): number {
    return this.board[pos]
  }

  /**
   * 设置指定位置的棋子
   */
  setPiece(pos: number, piece: number): void {
    this.board[pos] = piece
  }

  /**
   * 获取王的位置
   */
  getKingPos(color: PieceColor): number {
    return color === PieceColor.RED ? this.redKingPos : this.blackKingPos
  }

  /**
   * 获取整个棋盘数组（用于API传输）
   */
  getBoardArray(): number[] {
    return Array.from(this.board)
  }

  /**
   * 从数组恢复棋盘
   */
  static fromArray(array: number[]): BitBoard {
    const bb = new BitBoard()
    for (let i = 0; i < 256; i++) {
      bb.board[i] = array[i]
      if (array[i] === PieceCode.KING_RED) bb.redKingPos = i
      if (array[i] === PieceCode.KING_BLACK) bb.blackKingPos = i
    }
    bb.computeZobristHash()
    return bb
  }

  /**
   * 生成所有合法走法
   */
  generateMoves(color: PieceColor): Move[] {
    const moves: Move[] = []

    for (let pos = BOARD_CONFIG.VALID_START; pos <= BOARD_CONFIG.VALID_END; pos++) {
      const piece = this.board[pos]
      if (piece === PieceCode.EMPTY) continue

      const isPieceRed = BitBoard.isRed(piece)
      if ((color === PieceColor.RED && !isPieceRed) ||
          (color === PieceColor.BLACK && isPieceRed)) {
        continue
      }

      this.generatePieceMoves(pos, piece, color, moves)
    }

    return moves
  }

  private generatePieceMoves(from: number, piece: number, color: PieceColor, moves: Move[]): void {
    const type = BitBoard.getType(piece)

    switch (type) {
      case 1: this.generateKingMoves(from, moves); break
      case 2: this.generateAdvisorMoves(from, moves); break
      case 3: this.generateElephantMoves(from, moves); break
      case 4: this.generateHorseMoves(from, moves); break
      case 5: this.generateRookMoves(from, moves); break
      case 6: this.generateCannonMoves(from, moves); break
      case 7: this.generatePawnMoves(from, color, moves); break
    }
  }

  private generateKingMoves(from: number, moves: Move[]): void {
    const targets = KING_MOVES[from]
    for (const to of targets) {
      
      const targetPiece = this.board[to]
      if (targetPiece === PieceCode.EMPTY || this.isEnemy(targetPiece, from)) {
        moves.push({ from, to, piece: this.board[from] })
      }
    }
  }

  private generateAdvisorMoves(from: number, moves: Move[]): void {
    const targets = ADVISOR_MOVES[from]
    for (const to of targets) {
      
      const targetPiece = this.board[to]
      if (targetPiece === PieceCode.EMPTY || this.isEnemy(targetPiece, from)) {
        moves.push({ from, to, piece: this.board[from] })
      }
    }
  }

  private generateElephantMoves(from: number, moves: Move[]): void {
    const elephantMoves = ELEPHANT_MOVES[from]
    for (const move of elephantMoves) {
      const to = move.target
      const block = move.block

      if (this.board[block] !== PieceCode.EMPTY) continue

      const targetPiece = this.board[to]
      if (targetPiece === PieceCode.EMPTY || this.isEnemy(targetPiece, from)) {
        moves.push({ from, to, piece: this.board[from] })
      }
    }
  }

  private generateHorseMoves(from: number, moves: Move[]): void {
    const horseMoves = HORSE_MOVES[from]
    for (const move of horseMoves) {
      const to = move.target
      const block = move.block

      if (this.board[block] !== PieceCode.EMPTY) continue

      const targetPiece = this.board[to]
      if (targetPiece === PieceCode.EMPTY || this.isEnemy(targetPiece, from)) {
        moves.push({ from, to, piece: this.board[from] })
      }
    }
  }

  private generateRookMoves(from: number, moves: Move[]): void {
    const ray = ROOK_RAYS[from]
    this.generateSlidingMoves(from, ray.up, -16, moves)
    this.generateSlidingMoves(from, ray.down, 16, moves)
    this.generateSlidingMoves(from, ray.left, -1, moves)
    this.generateSlidingMoves(from, ray.right, 1, moves)
  }

  private generateSlidingMoves(from: number, end: number, delta: number, moves: Move[]): void {
    let current = from
    while (current !== end) {
      current += delta
      const targetPiece = this.board[current]

      if (targetPiece === PieceCode.EMPTY) {
        moves.push({ from, to: current, piece: this.board[from] })
      } else {
        if (this.isEnemy(targetPiece, from)) {
          moves.push({ from, to: current, piece: this.board[from] })
        }
        break
      }
    }
  }

  private generateCannonMoves(from: number, moves: Move[]): void {
    this.generateCannonDirection(from, -16, moves)
    this.generateCannonDirection(from, 16, moves)
    this.generateCannonDirection(from, -1, moves)
    this.generateCannonDirection(from, 1, moves)
  }

  private generateCannonDirection(from: number, delta: number, moves: Move[]): void {
    let current = from
    let foundBlock = false

    while (true) {
      current += delta
      const piece = this.board[current]

      if (piece === BOARD_CONFIG.SENTINEL) break

      if (!foundBlock) {
        if (piece === PieceCode.EMPTY) {
          moves.push({ from, to: current, piece: this.board[from] })
        } else {
          foundBlock = true
        }
      } else {
        if (piece !== PieceCode.EMPTY) {
          if (this.isEnemy(piece, from)) {
            moves.push({ from, to: current, piece: this.board[from] })
          }
          break
        }
      }
    }
  }

  private generatePawnMoves(from: number, color: PieceColor, moves: Move[]): void {
    const pawnMoves = PAWN_MOVES[from]
    const targets = color === PieceColor.RED ? pawnMoves.red : pawnMoves.black

    for (const to of targets as unknown as number[]) {
      const targetPiece = this.board[to]
      if (targetPiece === PieceCode.EMPTY || this.isEnemy(targetPiece, from)) {
        moves.push({ from, to, piece: this.board[from] })
      }
    }
  }

  private isEnemy(targetPiece: number, from: number): boolean {
    return targetPiece !== PieceCode.EMPTY &&
           (targetPiece & 0x08) !== (this.board[from] & 0x08)
  }

  /**
   * 执行走法
   * @returns 被吃掉的棋子
   */
  makeMove(move: Move): number {
    const captured = this.board[move.to]

    this.updateZobrist(move.from, this.board[move.from])
    if (captured !== PieceCode.EMPTY) {
      this.updateZobrist(move.to, captured)
    }

    this.board[move.to] = this.board[move.from]
    this.board[move.from] = PieceCode.EMPTY

    this.updateZobrist(move.to, this.board[move.to])

    if (move.piece === PieceCode.KING_RED) {
      this.redKingPos = move.to
    } else if (move.piece === PieceCode.KING_BLACK) {
      this.blackKingPos = move.to
    }

    return captured
  }

  /**
   * 撤销走法
   */
  unmakeMove(move: Move, captured: number): void {
    this.updateZobrist(move.to, this.board[move.to])

    this.board[move.from] = this.board[move.to]
    this.board[move.to] = captured

    this.updateZobrist(move.from, this.board[move.from])
    if (captured !== PieceCode.EMPTY) {
      this.updateZobrist(move.to, captured)
    }

    if (move.piece === PieceCode.KING_RED) {
      this.redKingPos = move.from
    } else if (move.piece === PieceCode.KING_BLACK) {
      this.blackKingPos = move.from
    }
  }

  /**
   * 检查是否被将军
   */
  isInCheck(color: PieceColor): boolean {
    const kingPos = color === PieceColor.RED ? this.redKingPos : this.blackKingPos
    return this.isAttacked(kingPos, color)
  }

  private isAttacked(pos: number, defenderColor: PieceColor): boolean {
    for (let from = BOARD_CONFIG.VALID_START; from <= BOARD_CONFIG.VALID_END; from++) {
      const piece = this.board[from]
      if (piece === PieceCode.EMPTY) continue

      const isAttackerRed = BitBoard.isRed(piece)
      if ((defenderColor === PieceColor.RED && isAttackerRed) ||
          (defenderColor === PieceColor.BLACK && !isAttackerRed)) {
        continue
      }

      if (this.canAttack(from, pos)) {
        return true
      }
    }
    return false
  }

  private canAttack(from: number, to: number): boolean {
    const piece = this.board[from]
    const type = BitBoard.getType(piece)

    switch (type) {
      case 1: return this.canKingAttack(from, to)
      case 4: return this.canHorseAttack(from, to)
      case 5: return this.canRookAttack(from, to)
      case 6: return this.canCannonAttack(from, to)
      case 7: return this.canPawnAttack(from, to, BitBoard.getColor(piece))
      default: return false
    }
  }

  private canKingAttack(from: number, to: number): boolean {
    if (BitBoard.col(from) === BitBoard.col(to)) {
      const min = Math.min(from, to)
      const max = Math.max(from, to)
      for (let p = min + 16; p < max; p += 16) {
        if (this.board[p] !== PieceCode.EMPTY) return false
      }
      return true
    }

    for (const target of KING_MOVES[from]) {
      if (target === to) return true
    }
    return false
  }

  private canHorseAttack(from: number, to: number): boolean {
    const moves = HORSE_MOVES[from]
    for (const move of moves) {
      if (move.target === to) {
        return this.board[move.block] === PieceCode.EMPTY
      }
    }
    return false
  }

  private canRookAttack(from: number, to: number): boolean {
    if (BitBoard.row(from) !== BitBoard.row(to) && BitBoard.col(from) !== BitBoard.col(to)) {
      return false
    }

    const delta = BitBoard.row(from) === BitBoard.row(to)
      ? (to > from ? 1 : -1)
      : (to > from ? 16 : -16)

    for (let p = from + delta; p !== to; p += delta) {
      if (this.board[p] !== PieceCode.EMPTY) return false
    }
    return true
  }

  private canCannonAttack(from: number, to: number): boolean {
    if (BitBoard.row(from) !== BitBoard.row(to) && BitBoard.col(from) !== BitBoard.col(to)) {
      return false
    }

    const delta = BitBoard.row(from) === BitBoard.row(to)
      ? (to > from ? 1 : -1)
      : (to > from ? 16 : -16)

    let blockCount = 0
    for (let p = from + delta; p !== to; p += delta) {
      if (this.board[p] !== PieceCode.EMPTY) {
        blockCount++
        if (blockCount > 1) return false
      }
    }
    return blockCount === 1
  }

  private canPawnAttack(from: number, to: number, color: PieceColor): boolean {
    const moves = PAWN_MOVES[from]
    const targets = color === PieceColor.RED ? moves.red : moves.black
    return (targets as unknown as number[]).includes(to)
  }

  /**
   * 计算Zobrist哈希
   */
  private computeZobristHash(): void {
    this.zobristHash = BigInt(0)
    for (let pos = BOARD_CONFIG.VALID_START; pos <= BOARD_CONFIG.VALID_END; pos++) {
      const piece = this.board[pos]
      if (piece !== PieceCode.EMPTY) {
        this.zobristHash ^= BigInt(ZOBRIST_KEYS[(pos << 4) | piece])
      }
    }
  }

  private updateZobrist(pos: number, piece: number): void {
    this.zobristHash ^= BigInt(ZOBRIST_KEYS[(pos << 4) | piece])
  }

  getZobristHash(): bigint {
    return this.zobristHash
  }

  /**
   * 复制棋盘
   */
  copy(): BitBoard {
    const copy = new BitBoard()
    copy.board.set(this.board)
    copy.redKingPos = this.redKingPos
    copy.blackKingPos = this.blackKingPos
    copy.zobristHash = this.zobristHash
    return copy
  }
}

export interface Move {
  from: number
  to: number
  piece: number
}
