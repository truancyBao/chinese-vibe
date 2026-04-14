package com.chinesechess.engine;

import com.chinesechess.engine.config.SearchConfig;
import com.chinesechess.engine.constants.MoveTables;
import com.chinesechess.model.PieceColor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SearchEngineEvaluationTest {

    private SearchEngine searchEngine;

    @BeforeEach
    void setUp() {
        SearchConfig config = new SearchConfig();
        config.setEnableTranspositionTable(true);
        config.setEnableHistoryHeuristic(true);

        searchEngine = new SearchEngine();
        searchEngine.setConfig(config);
        ReflectionTestUtils.setField(searchEngine, "transpositionTable", new TranspositionTable(config));
        ReflectionTestUtils.setField(searchEngine, "historyHeuristic", new HistoryHeuristic(config));
    }

    @Test
    void mirroredBoardsShouldHaveOppositeScores() {
        BitBoard redBoard = new BitBoard(true);
        redBoard.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        redBoard.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        redBoard.setPiece(BitBoard.pos(6, 4), MoveTables.PAWN_RED);
        redBoard.recomputeState();

        BitBoard blackBoard = new BitBoard(true);
        blackBoard.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        blackBoard.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        blackBoard.setPiece(BitBoard.pos(3, 4), MoveTables.PAWN_BLACK);
        blackBoard.recomputeState();

        int redScore = evaluate(redBoard, PieceColor.RED);
        int blackScore = evaluate(blackBoard, PieceColor.RED);

        assertEquals(redScore, -blackScore);
    }

    @Test
    void crossedRiverPawnShouldScoreHigherThanUncrossedPawn() {
        BitBoard uncrossedBoard = new BitBoard(true);
        uncrossedBoard.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        uncrossedBoard.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        uncrossedBoard.setPiece(BitBoard.pos(4, 4), MoveTables.PAWN_RED);
        uncrossedBoard.recomputeState();

        BitBoard crossedBoard = new BitBoard(true);
        crossedBoard.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        crossedBoard.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        crossedBoard.setPiece(BitBoard.pos(5, 4), MoveTables.PAWN_RED);
        crossedBoard.recomputeState();

        assertTrue(evaluate(crossedBoard, PieceColor.RED) > evaluate(uncrossedBoard, PieceColor.RED));
    }

    @Test
    void connectedCenterPawnShouldScoreHigherThanEdgePawn() {
        BitBoard edgeBoard = new BitBoard(true);
        edgeBoard.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        edgeBoard.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        edgeBoard.setPiece(BitBoard.pos(5, 0), MoveTables.PAWN_RED);
        edgeBoard.recomputeState();

        BitBoard centerBoard = new BitBoard(true);
        centerBoard.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        centerBoard.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        centerBoard.setPiece(BitBoard.pos(5, 4), MoveTables.PAWN_RED);
        centerBoard.setPiece(BitBoard.pos(5, 5), MoveTables.PAWN_RED);
        centerBoard.recomputeState();

        assertTrue(evaluate(centerBoard, PieceColor.RED) > evaluate(edgeBoard, PieceColor.RED));
    }

    @Test
    void activeRookShouldScoreHigherThanBlockedRook() {
        BitBoard blockedBoard = new BitBoard(true);
        blockedBoard.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        blockedBoard.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        blockedBoard.setPiece(BitBoard.pos(1, 4), MoveTables.ROOK_RED);
        blockedBoard.setPiece(BitBoard.pos(2, 4), MoveTables.PAWN_RED);
        blockedBoard.recomputeState();

        BitBoard openBoard = new BitBoard(true);
        openBoard.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        openBoard.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        openBoard.setPiece(BitBoard.pos(1, 4), MoveTables.ROOK_RED);
        openBoard.recomputeState();

        assertTrue(evaluate(openBoard, PieceColor.RED) > evaluate(blockedBoard, PieceColor.RED));
    }

    @Test
    void hangingRookShouldScoreWorseThanDefendedRook() {
        BitBoard hangingBoard = new BitBoard(true);
        hangingBoard.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        hangingBoard.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        hangingBoard.setPiece(BitBoard.pos(4, 4), MoveTables.ROOK_RED);
        hangingBoard.setPiece(BitBoard.pos(7, 4), MoveTables.CANNON_BLACK);
        hangingBoard.setPiece(BitBoard.pos(6, 4), MoveTables.PAWN_RED);
        hangingBoard.recomputeState();

        BitBoard defendedBoard = new BitBoard(true);
        defendedBoard.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        defendedBoard.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        defendedBoard.setPiece(BitBoard.pos(4, 4), MoveTables.ROOK_RED);
        defendedBoard.setPiece(BitBoard.pos(4, 3), MoveTables.HORSE_RED);
        defendedBoard.setPiece(BitBoard.pos(7, 4), MoveTables.CANNON_BLACK);
        defendedBoard.setPiece(BitBoard.pos(6, 4), MoveTables.PAWN_RED);
        defendedBoard.recomputeState();

        assertTrue(evaluate(defendedBoard, PieceColor.RED) > evaluate(hangingBoard, PieceColor.RED));
    }

    @Test
    void searchShouldAvoidLeavingRookHangingForFree() {
        SearchConfig config = new SearchConfig();
        config.setEnableIterativeDeepening(false);
        config.setEnableQuiescenceSearch(true);
        config.setEnableTranspositionTable(true);
        config.setEnableHistoryHeuristic(true);
        config.setMaxDepth(2);

        SearchEngine engine = new SearchEngine();
        engine.setConfig(config);
        ReflectionTestUtils.setField(engine, "transpositionTable", new TranspositionTable(config));
        ReflectionTestUtils.setField(engine, "historyHeuristic", new HistoryHeuristic(config));

        BitBoard board = new BitBoard(true);
        board.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        board.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        board.setPiece(BitBoard.pos(4, 4), MoveTables.ROOK_RED);
        board.setPiece(BitBoard.pos(4, 3), MoveTables.HORSE_RED);
        board.setPiece(BitBoard.pos(7, 4), MoveTables.CANNON_BLACK);
        board.setPiece(BitBoard.pos(6, 4), MoveTables.PAWN_RED);
        board.recomputeState();

        SearchEngine.SearchResult result = engine.search(board, PieceColor.RED, 5_000);

        assertTrue(result != null);
        assertTrue(!(result.from == BitBoard.pos(4, 3) && result.to == BitBoard.pos(2, 4)));
    }

    @Test
    void searchShouldAvoidRookForAdvisorTrade() {
        SearchConfig config = new SearchConfig();
        config.setEnableIterativeDeepening(false);
        config.setEnableQuiescenceSearch(true);
        config.setEnableTranspositionTable(true);
        config.setEnableHistoryHeuristic(true);
        config.setMaxDepth(2);

        SearchEngine engine = new SearchEngine();
        engine.setConfig(config);
        ReflectionTestUtils.setField(engine, "transpositionTable", new TranspositionTable(config));
        ReflectionTestUtils.setField(engine, "historyHeuristic", new HistoryHeuristic(config));

        BitBoard board = new BitBoard(true);
        board.setPiece(BitBoard.pos(0, 4), MoveTables.KING_RED);
        board.setPiece(BitBoard.pos(4, 4), MoveTables.PAWN_RED);
        board.setPiece(BitBoard.pos(7, 3), MoveTables.ROOK_RED);
        board.setPiece(BitBoard.pos(9, 3), MoveTables.ADVISOR_BLACK);
        board.setPiece(BitBoard.pos(9, 4), MoveTables.KING_BLACK);
        board.recomputeState();

        SearchEngine.SearchResult result = engine.search(board, PieceColor.RED, 5_000);

        assertTrue(result != null);
        assertTrue(!(result.from == BitBoard.pos(7, 3) && result.to == BitBoard.pos(9, 3)));
    }

    private int evaluate(BitBoard board, PieceColor color) {
        return (int) ReflectionTestUtils.invokeMethod(searchEngine, "evaluate", board, color);
    }
}
