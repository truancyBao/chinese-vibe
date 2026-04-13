export enum PieceType {
  KING = 'king', // 将/帅
  ADVISOR = 'advisor', // 士
  ELEPHANT = 'elephant', // 象
  HORSE = 'horse', // 马
  ROOK = 'rook', // 车
  CANNON = 'cannon', // 炮
  PAWN = 'pawn' // 兵/卒
}

export enum PieceColor {
  RED = 'red',
  BLACK = 'black'
}

export interface Position {
  row: number // 0-9
  col: number // 0-8
}

export interface Piece {
  type: PieceType
  color: PieceColor
  position: Position
}

export interface Move {
  from: Position
  to: Position
  piece: Piece
  captured?: Piece
}

export type Board = (Piece | null)[][] // 10x9 grid

export interface GameState {
  board: Board
  currentTurn: PieceColor
  moveHistory: Move[]
  isCheck: boolean
  isCheckmate: boolean
  winner?: PieceColor
  gameOverReason?: 'checkmate' | 'stalemate'
}
