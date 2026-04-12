package com.chinesechess.engine;

import com.chinesechess.engine.constants.MoveTables;
import com.chinesechess.model.PieceColor;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BitBoardRuleTest {

    @Test
    void blackPawnCannotMoveSidewaysBeforeCrossingRiver() {
        BitBoard board = new BitBoard();

        List<BitBoard.Move> moves = board.generateMoves(PieceColor.BLACK);

        assertFalse(containsMove(moves, 6, 0, 6, 1));
        assertFalse(containsMove(moves, 6, 2, 6, 1));
        assertTrue(containsMove(moves, 6, 0, 5, 0));
    }

    @Test
    void blackPawnCanMoveSidewaysAfterCrossingRiver() {
        BitBoard board = new BitBoard(true);
        board.setPiece(BitBoard.pos(4, 4), MoveTables.PAWN_BLACK);
        board.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        board.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        board.recomputeState();

        List<BitBoard.Move> moves = board.generateMoves(PieceColor.BLACK);

        assertTrue(containsMove(moves, 4, 4, 3, 4));
        assertTrue(containsMove(moves, 4, 4, 4, 3));
        assertTrue(containsMove(moves, 4, 4, 4, 5));
    }

    @Test
    void elephantCannotCrossRiver() {
        BitBoard board = new BitBoard(true);
        board.setPiece(BitBoard.pos(4, 2), MoveTables.ELEPHANT_RED);
        board.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        board.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        board.recomputeState();

        List<BitBoard.Move> moves = board.generateMoves(PieceColor.RED);

        assertFalse(containsMove(moves, 4, 2, 6, 4));
        assertTrue(containsMove(moves, 4, 2, 2, 0));
        assertTrue(containsMove(moves, 4, 2, 2, 4));
    }

    @Test
    void horseMoveRequiresClearLeg() {
        BitBoard blockedBoard = new BitBoard(true);
        blockedBoard.setPiece(BitBoard.pos(4, 4), MoveTables.HORSE_RED);
        blockedBoard.setPiece(BitBoard.pos(5, 4), MoveTables.PAWN_RED);
        blockedBoard.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        blockedBoard.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        blockedBoard.recomputeState();

        List<BitBoard.Move> blockedMoves = blockedBoard.generateMoves(PieceColor.RED);
        assertFalse(containsMove(blockedMoves, 4, 4, 6, 3));
        assertFalse(containsMove(blockedMoves, 4, 4, 6, 5));

        BitBoard clearBoard = new BitBoard(true);
        clearBoard.setPiece(BitBoard.pos(4, 4), MoveTables.HORSE_RED);
        clearBoard.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        clearBoard.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        clearBoard.recomputeState();

        List<BitBoard.Move> clearMoves = clearBoard.generateMoves(PieceColor.RED);
        assertTrue(containsMove(clearMoves, 4, 4, 6, 3));
        assertTrue(containsMove(clearMoves, 4, 4, 6, 5));
    }

    private boolean containsMove(List<BitBoard.Move> moves, int fromRow, int fromCol, int toRow, int toCol) {
        int from = BitBoard.pos(fromRow, fromCol);
        int to = BitBoard.pos(toRow, toCol);
        return moves.stream().anyMatch(move -> move.from == from && move.to == to);
    }
}
