package com.chinesechess.model;

import lombok.Data;

@Data
public class ChessBoard {
    private Piece[][] board;
    private PieceColor currentTurn;
    private boolean isCheck;
    private boolean isCheckmate;
    private PieceColor winner;
    
    public ChessBoard() {
        this.board = new Piece[10][9];
        this.currentTurn = PieceColor.RED;
        initializeBoard();
    }
    
    private void initializeBoard() {
        // 红方棋子 (下方)
        board[9][0] = new Piece(PieceType.ROOK, PieceColor.RED, 9, 0);
        board[9][1] = new Piece(PieceType.HORSE, PieceColor.RED, 9, 1);
        board[9][2] = new Piece(PieceType.ELEPHANT, PieceColor.RED, 9, 2);
        board[9][3] = new Piece(PieceType.ADVISOR, PieceColor.RED, 9, 3);
        board[9][4] = new Piece(PieceType.KING, PieceColor.RED, 9, 4);
        board[9][5] = new Piece(PieceType.ADVISOR, PieceColor.RED, 9, 5);
        board[9][6] = new Piece(PieceType.ELEPHANT, PieceColor.RED, 9, 6);
        board[9][7] = new Piece(PieceType.HORSE, PieceColor.RED, 9, 7);
        board[9][8] = new Piece(PieceType.ROOK, PieceColor.RED, 9, 8);
        board[7][1] = new Piece(PieceType.CANNON, PieceColor.RED, 7, 1);
        board[7][7] = new Piece(PieceType.CANNON, PieceColor.RED, 7, 7);
        board[6][0] = new Piece(PieceType.PAWN, PieceColor.RED, 6, 0);
        board[6][2] = new Piece(PieceType.PAWN, PieceColor.RED, 6, 2);
        board[6][4] = new Piece(PieceType.PAWN, PieceColor.RED, 6, 4);
        board[6][6] = new Piece(PieceType.PAWN, PieceColor.RED, 6, 6);
        board[6][8] = new Piece(PieceType.PAWN, PieceColor.RED, 6, 8);
        
        // 黑方棋子 (上方)
        board[0][0] = new Piece(PieceType.ROOK, PieceColor.BLACK, 0, 0);
        board[0][1] = new Piece(PieceType.HORSE, PieceColor.BLACK, 0, 1);
        board[0][2] = new Piece(PieceType.ELEPHANT, PieceColor.BLACK, 0, 2);
        board[0][3] = new Piece(PieceType.ADVISOR, PieceColor.BLACK, 0, 3);
        board[0][4] = new Piece(PieceType.KING, PieceColor.BLACK, 0, 4);
        board[0][5] = new Piece(PieceType.ADVISOR, PieceColor.BLACK, 0, 5);
        board[0][6] = new Piece(PieceType.ELEPHANT, PieceColor.BLACK, 0, 6);
        board[0][7] = new Piece(PieceType.HORSE, PieceColor.BLACK, 0, 7);
        board[0][8] = new Piece(PieceType.ROOK, PieceColor.BLACK, 0, 8);
        board[2][1] = new Piece(PieceType.CANNON, PieceColor.BLACK, 2, 1);
        board[2][7] = new Piece(PieceType.CANNON, PieceColor.BLACK, 2, 7);
        board[3][0] = new Piece(PieceType.PAWN, PieceColor.BLACK, 3, 0);
        board[3][2] = new Piece(PieceType.PAWN, PieceColor.BLACK, 3, 2);
        board[3][4] = new Piece(PieceType.PAWN, PieceColor.BLACK, 3, 4);
        board[3][6] = new Piece(PieceType.PAWN, PieceColor.BLACK, 3, 6);
        board[3][8] = new Piece(PieceType.PAWN, PieceColor.BLACK, 3, 8);
    }
    
    public Piece getPiece(int row, int col) {
        if (row < 0 || row >= 10 || col < 0 || col >= 9) {
            return null;
        }
        return board[row][col];
    }
    
    public void setPiece(int row, int col, Piece piece) {
        if (row >= 0 && row < 10 && col >= 0 && col < 9) {
            board[row][col] = piece;
            if (piece != null) {
                piece.setRow(row);
                piece.setCol(col);
            }
        }
    }
    
    public void movePiece(int fromRow, int fromCol, int toRow, int toCol) {
        Piece piece = getPiece(fromRow, fromCol);
        if (piece != null) {
            setPiece(toRow, toCol, piece);
            setPiece(fromRow, fromCol, null);
        }
    }
    
    public void switchTurn() {
        currentTurn = (currentTurn == PieceColor.RED) ? PieceColor.BLACK : PieceColor.RED;
    }
}