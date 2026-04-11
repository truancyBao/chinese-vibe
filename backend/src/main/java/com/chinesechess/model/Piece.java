package com.chinesechess.model;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class Piece {
    private PieceType type;
    private PieceColor color;
    private int row;
    private int col;
    
    public Piece(Piece other) {
        this.type = other.type;
        this.color = other.color;
        this.row = other.row;
        this.col = other.col;
    }
}