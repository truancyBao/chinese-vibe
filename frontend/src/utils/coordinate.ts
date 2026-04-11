/**
 * 坐标系转换工具
 * 
 * 核心思想：分离逻辑坐标和视图坐标
 * - 逻辑坐标：固定不变，红方在下 (row 7-9)，黑方在上 (row 0-2)
 * - 视图坐标：根据玩家颜色动态转换，玩家视角始终在下
 * - 后端 AI：始终使用逻辑坐标通信
 */

import type { Position } from '@/types/chess'
import { PieceColor } from '@/types/chess'

export class CoordinateTransformer {
  private playerIsRed: boolean
  
  constructor(playerColor: PieceColor) {
    this.playerIsRed = playerColor === PieceColor.RED
  }
  
  /**
   * 逻辑坐标 → 视图坐标
   * 当玩家执黑时，需要垂直翻转 (row' = 9 - row)
   */
  toView(logical: Position): Position {
    if (this.playerIsRed) {
      return logical
    }
    // 执黑时翻转
    return {
      row: 9 - logical.row,
      col: logical.col
    }
  }
  
  /**
   * 视图坐标 → 逻辑坐标
   */
  toLogical(view: Position): Position {
    if (this.playerIsRed) {
      return view
    }
    return {
      row: 9 - view.row,
      col: view.col
    }
  }
  
  /**
   * 批量转换位置数组
   */
  toViewArray(positions: Position[]): Position[] {
    return positions.map(p => this.toView(p))
  }
  
  toLogicalArray(positions: Position[]): Position[] {
    return positions.map(p => this.toLogical(p))
  }
}

/**
 * 中国象棋记谱转换工具
 * 将坐标转换为标准记谱格式，如 "炮二平五"、"马八进七"
 */
export class ChessNotation {
  // 红方数字（中文数字，从右到左）
  private static readonly RED_NUMBERS = ['一', '二', '三', '四', '五', '六', '七', '八', '九']
  // 黑方数字（阿拉伯数字，从左到右）
  private static readonly BLACK_NUMBERS = ['1', '2', '3', '4', '5', '6', '7', '8', '9']
  // 棋子名称（红方）
  private static readonly RED_NAMES: Record<string, string> = {
    king: '帅',
    advisor: '仕',
    elephant: '相',
    horse: '马',
    rook: '车',
    cannon: '炮',
    pawn: '兵'
  }
  // 棋子名称（黑方）
  private static readonly BLACK_NAMES: Record<string, string> = {
    king: '将',
    advisor: '士',
    elephant: '象',
    horse: '马',
    rook: '车',
    cannon: '炮',
    pawn: '卒'
  }
  // 进退平
  private static readonly ACTIONS = ['进', '退', '平']
  
  /**
   * 将移动转换为标准记谱
   * @param pieceType 棋子类型
   * @param color 棋子颜色
   * @param from 起始位置（逻辑坐标）
   * @param to 目标位置（逻辑坐标）
   * @returns 记谱字符串，如 "炮二平五"
   */
  static toNotation(
    pieceType: string, 
    color: PieceColor, 
    from: Position, 
    to: Position
  ): string {
    const isRed = color === PieceColor.RED
    const pieceName = isRed ? this.RED_NAMES[pieceType] : this.BLACK_NAMES[pieceType]
    
    // 确定列号（从右到左为 1-9）
    // 逻辑坐标：col 0-8，从右到左对应红方 9-1，黑方 1-9
    let fromCol: number
    if (isRed) {
      // 红方从右到左：col 0 → 9, col 8 → 1
      fromCol = 9 - from.col
    } else {
      // 黑方从左到右：col 0 → 1, col 8 → 9
      fromCol = from.col + 1
    }
    
    const fromColStr = isRed ? this.RED_NUMBERS[fromCol - 1] : this.BLACK_NUMBERS[fromCol - 1]
    
    // 判断移动方向
    const rowDiff = to.row - from.row
    const colDiff = to.col - from.col
    
    if (colDiff === 0) {
      // 垂直移动：进/退
      const isForward = isRed ? rowDiff < 0 : rowDiff > 0
      const action = isForward ? this.ACTIONS[0] : this.ACTIONS[1] // 进/退
      const steps = Math.abs(rowDiff)
      const stepStr = isRed ? this.RED_NUMBERS[steps - 1] : this.BLACK_NUMBERS[steps - 1]
      return `${pieceName}${fromColStr}${action}${stepStr}`
    } else {
      // 水平移动：平
      let toCol: number
      if (isRed) {
        toCol = 9 - to.col
      } else {
        toCol = to.col + 1
      }
      const toColStr = isRed ? this.RED_NUMBERS[toCol - 1] : this.BLACK_NUMBERS[toCol - 1]
      return `${pieceName}${fromColStr}${this.ACTIONS[2]}${toColStr}` // 平
    }
  }
  
  /**
   * 将逻辑坐标转换为前端显示坐标（用于调试）
   * 显示为 (行,列) 格式
   */
  static toDisplayCoord(pos: Position): string {
    return `(${pos.row},${pos.col})`
  }
}

/**
 * 棋盘位置工具
 */
export class BoardPosition {
  /**
   * 检查位置是否在九宫格内
   */
  static isInPalace(row: number, col: number, isUpper: boolean): boolean {
    if (col < 3 || col > 5) return false
    if (isUpper) {
      return row >= 0 && row <= 2
    } else {
      return row >= 7 && row <= 9
    }
  }
  
  /**
   * 检查是否过河
   */
  static hasCrossedRiver(row: number, color: PieceColor): boolean {
    if (color === PieceColor.RED) {
      return row <= 4  // 红方向上走，row 减小
    } else {
      return row >= 5  // 黑方向下走，row 增大
    }
  }
  
  /**
   * 检查是否在初始行或河界（兵卒未过河）
   */
  static isPawnInitialOrRiver(row: number): boolean {
    return row >= 3 && row <= 6
  }
}
