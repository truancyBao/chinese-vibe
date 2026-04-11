package com.chinesechess.service;

import com.chinesechess.model.*;
import org.springframework.stereotype.Service;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class ChessAiService {
    
    private static final int[][] PIECE_VALUES = {
        {10000, 200, 200, 400, 900, 450, 100}, // 红方
        {10000, 200, 200, 400, 900, 450, 100}  // 黑方
    };
    
    private int searchDepth = 0;
    private long startTime = 0;
    private long timeLimit = 0;
    
    public Move findBestMove(ChessBoard board, PieceColor aiColor, long timeLimit) {
        log.info("AI开始思考，颜色: {}, 时间限制: {}ms", aiColor, timeLimit);
        
        this.startTime = System.currentTimeMillis();
        this.timeLimit = timeLimit;
        List<Move> allMoves = getAllPossibleMoves(board, aiColor);
        
        if (allMoves.isEmpty()) {
            log.warn("没有可用的移动");
            return null;
        }
        
        Move bestMove = allMoves.get(0);
        int bestScore = Integer.MIN_VALUE;
        
        // 迭代加深搜索
        int depth = 1;
        while (System.currentTimeMillis() - startTime < timeLimit) {
            searchDepth = depth;
            log.debug("搜索深度: {}", depth);
            
            for (Move move : allMoves) {
                // 模拟移动
                Piece captured = simulateMove(board, move);
                
                // 使用minimax算法评估
                int score = minimax(board, depth - 1, Integer.MIN_VALUE, Integer.MAX_VALUE, false, aiColor);
                
                // 恢复
                undoMove(board, move, captured);
                
                if (score > bestScore) {
                    bestScore = score;
                    bestMove = move;
                }
            }
            
            depth++;
        }
        
        log.info("AI思考完成，最佳移动: ({},{}) -> ({},{})，分数: {}，搜索深度: {}", 
                bestMove.getFromRow(), bestMove.getFromCol(), 
                bestMove.getToRow(), bestMove.getToCol(), 
                bestScore, searchDepth);
        
        return bestMove;
    }
    
    public int getCurrentSearchDepth() {
        return searchDepth;
    }
    
    private List<Move> getAllPossibleMoves(ChessBoard board, PieceColor color) {
        List<Move> moves = new ArrayList<>();
        
        for (int row = 0; row < 10; row++) {
            for (int col = 0; col < 9; col++) {
                Piece piece = board.getPiece(row, col);
                if (piece != null && piece.getColor() == color) {
                    List<int[]> validMoves = getValidMoves(board, piece);
                    for (int[] to : validMoves) {
                        // 模拟移动，检查是否会导致自己的将/帅被吃（非法走法）
                        Move move = new Move(row, col, to[0], to[1], piece);
                        Piece captured = simulateMove(board, move);
                        
                        // 检查移动后自己的将/帅是否安全
                        boolean kingSafe = !isInCheck(board, color);
                        
                        // 恢复
                        undoMove(board, move, captured);
                        
                        // 只添加合法走法（不送将）
                        if (kingSafe) {
                            moves.add(move);
                        }
                    }
                }
            }
        }
        
        return moves;
    }
    
    private List<int[]> getValidMoves(ChessBoard board, Piece piece) {
        List<int[]> moves = new ArrayList<>();
        int row = piece.getRow();
        int col = piece.getCol();
        
        switch (piece.getType()) {
            case KING:
                addKingMoves(board, piece, row, col, moves);
                break;
            case ADVISOR:
                addAdvisorMoves(board, piece, row, col, moves);
                break;
            case ELEPHANT:
                addElephantMoves(board, piece, row, col, moves);
                break;
            case HORSE:
                addHorseMoves(board, piece, row, col, moves);
                break;
            case ROOK:
                addRookMoves(board, piece, row, col, moves);
                break;
            case CANNON:
                addCannonMoves(board, piece, row, col, moves);
                break;
            case PAWN:
                addPawnMoves(board, piece, row, col, moves);
                break;
        }
        
        return moves;
    }
    
    private void addKingMoves(ChessBoard board, Piece piece, int row, int col, List<int[]> moves) {
        // 将/帅只能在九宫格内移动 - 基于当前位置判断九宫格
        boolean inUpperPalace = row <= 2;
        int palaceStart = inUpperPalace ? 0 : 7;
        int palaceEnd = inUpperPalace ? 2 : 9;
        
        int[][] directions = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] dir : directions) {
            int newRow = row + dir[0];
            int newCol = col + dir[1];
            if (newRow >= palaceStart && newRow <= palaceEnd && newCol >= 3 && newCol <= 5) {
                if (isEmptyOrEnemy(board, newRow, newCol, piece.getColor())) {
                    moves.add(new int[]{newRow, newCol});
                }
            }
        }
    }
    
    private void addAdvisorMoves(ChessBoard board, Piece piece, int row, int col, List<int[]> moves) {
        // 士只能在九宫格内移动 - 基于当前位置判断九宫格
        boolean inUpperPalace = row <= 2;
        int palaceStart = inUpperPalace ? 0 : 7;
        int palaceEnd = inUpperPalace ? 2 : 9;
        
        int[][] directions = {{-1, -1}, {-1, 1}, {1, -1}, {1, 1}};
        for (int[] dir : directions) {
            int newRow = row + dir[0];
            int newCol = col + dir[1];
            if (newRow >= palaceStart && newRow <= palaceEnd && newCol >= 3 && newCol <= 5) {
                if (isEmptyOrEnemy(board, newRow, newCol, piece.getColor())) {
                    moves.add(new int[]{newRow, newCol});
                }
            }
        }
    }
    
    private void addElephantMoves(ChessBoard board, Piece piece, int row, int col, List<int[]> moves) {
        int[][] movesData = {
            {row - 2, col - 2, row - 1, col - 1},
            {row - 2, col + 2, row - 1, col + 1},
            {row + 2, col - 2, row + 1, col - 1},
            {row + 2, col + 2, row + 1, col + 1}
        };
        
        // 象走田字，不能过河 - 只能在本方半区
        // 上半区象只能走到row 0-4，下半区象只能走到row 5-9
        boolean inUpperHalf = row <= 4;
        
        for (int[] move : movesData) {
            int newRow = move[0];
            int newCol = move[1];
            int blockRow = move[2];
            int blockCol = move[3];
            
            if (newRow >= 0 && newRow <= 9 && newCol >= 0 && newCol <= 8) {
                if (board.getPiece(blockRow, blockCol) == null) {
                    // 象不能过河：上半区的象只能在上半区(0-4)，下半区的象只能在下半区(5-9)
                    if (inUpperHalf && newRow <= 4) {
                        if (isEmptyOrEnemy(board, newRow, newCol, piece.getColor())) {
                            moves.add(new int[]{newRow, newCol});
                        }
                    } else if (!inUpperHalf && newRow >= 5) {
                        if (isEmptyOrEnemy(board, newRow, newCol, piece.getColor())) {
                            moves.add(new int[]{newRow, newCol});
                        }
                    }
                }
            }
        }
    }
    
    private void addHorseMoves(ChessBoard board, Piece piece, int row, int col, List<int[]> moves) {
        int[][] movesData = {
            {row - 2, col - 1, row - 1, col},
            {row - 2, col + 1, row - 1, col},
            {row - 1, col - 2, row, col - 1},
            {row - 1, col + 2, row, col + 1},
            {row + 1, col - 2, row, col - 1},
            {row + 1, col + 2, row, col + 1},
            {row + 2, col - 1, row + 1, col},
            {row + 2, col + 1, row + 1, col}
        };
        
        for (int[] move : movesData) {
            int newRow = move[0];
            int newCol = move[1];
            int blockRow = move[2];
            int blockCol = move[3];
            
            if (newRow >= 0 && newRow <= 9 && newCol >= 0 && newCol <= 8) {
                if (board.getPiece(blockRow, blockCol) == null) {
                    if (isEmptyOrEnemy(board, newRow, newCol, piece.getColor())) {
                        moves.add(new int[]{newRow, newCol});
                    }
                }
            }
        }
    }
    
    private void addRookMoves(ChessBoard board, Piece piece, int row, int col, List<int[]> moves) {
        int[][] directions = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] dir : directions) {
            int newRow = row + dir[0];
            int newCol = col + dir[1];
            while (newRow >= 0 && newRow <= 9 && newCol >= 0 && newCol <= 8) {
                Piece target = board.getPiece(newRow, newCol);
                if (target != null) {
                    if (target.getColor() != piece.getColor()) {
                        moves.add(new int[]{newRow, newCol});
                    }
                    break;
                }
                moves.add(new int[]{newRow, newCol});
                newRow += dir[0];
                newCol += dir[1];
            }
        }
    }
    
    private void addCannonMoves(ChessBoard board, Piece piece, int row, int col, List<int[]> moves) {
        int[][] directions = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
        for (int[] dir : directions) {
            int newRow = row + dir[0];
            int newCol = col + dir[1];
            boolean hasJumped = false;
            while (newRow >= 0 && newRow <= 9 && newCol >= 0 && newCol <= 8) {
                Piece target = board.getPiece(newRow, newCol);
                if (!hasJumped) {
                    if (target == null) {
                        moves.add(new int[]{newRow, newCol});
                    } else {
                        hasJumped = true;
                    }
                } else {
                    if (target != null) {
                        if (target.getColor() != piece.getColor()) {
                            moves.add(new int[]{newRow, newCol});
                        }
                        break;
                    }
                }
                newRow += dir[0];
                newCol += dir[1];
            }
        }
    }
    
    private void addPawnMoves(ChessBoard board, Piece piece, int row, int col, List<int[]> moves) {
        // 兵/卒移动规则：
        // - 红方兵从row 3出发，向前是向下(row+1)，走到row>=5算过河
        // - 黑方卒从row 6出发，向前是向上(row-1)，走到row<=4算过河
        // - 没过河时(row=3,4,5,6)不能左右，过河后(row<=2 或 row>=7)可以左右
        
        // 没过河的行：row 3,4,5,6 (初始行3,6 或 河界4,5)
        boolean pawnAtInitialOrRiver = (row >= 3 && row <= 6);
        
        // 向前移动：基于颜色判断方向
        if (piece.getColor() == PieceColor.RED) {
            // 红方兵向前是向下(row+1)
            if (row + 1 <= 9 && isEmptyOrEnemy(board, row + 1, col, piece.getColor())) {
                moves.add(new int[]{row + 1, col});
            }
        } else {
            // 黑方卒向前是向上(row-1)
            if (row - 1 >= 0 && isEmptyOrEnemy(board, row - 1, col, piece.getColor())) {
                moves.add(new int[]{row - 1, col});
            }
        }
        
        // 左右移动：只有过河后才能（不在初始行和河界）
        if (!pawnAtInitialOrRiver) {
            if (col - 1 >= 0 && isEmptyOrEnemy(board, row, col - 1, piece.getColor())) {
                moves.add(new int[]{row, col - 1});
            }
            if (col + 1 <= 8 && isEmptyOrEnemy(board, row, col + 1, piece.getColor())) {
                moves.add(new int[]{row, col + 1});
            }
        }
    }
    
    private boolean isEmptyOrEnemy(ChessBoard board, int row, int col, PieceColor color) {
        Piece target = board.getPiece(row, col);
        return target == null || target.getColor() != color;
    }
    
    private Piece simulateMove(ChessBoard board, Move move) {
        Piece piece = board.getPiece(move.getFromRow(), move.getFromCol());
        Piece captured = board.getPiece(move.getToRow(), move.getToCol());
        
        board.setPiece(move.getToRow(), move.getToCol(), piece);
        board.setPiece(move.getFromRow(), move.getFromCol(), null);
        
        return captured;
    }
    
    private void undoMove(ChessBoard board, Move move, Piece captured) {
        Piece piece = board.getPiece(move.getToRow(), move.getToCol());
        
        board.setPiece(move.getFromRow(), move.getFromCol(), piece);
        board.setPiece(move.getToRow(), move.getToCol(), captured);
    }
    
    // 检查某方是否被将军
    private boolean isInCheck(ChessBoard board, PieceColor color) {
        // 找到将/帅的位置
        int kingRow = -1, kingCol = -1;
        for (int row = 0; row < 10; row++) {
            for (int col = 0; col < 9; col++) {
                Piece piece = board.getPiece(row, col);
                if (piece != null && piece.getType() == PieceType.KING && piece.getColor() == color) {
                    kingRow = row;
                    kingCol = col;
                    break;
                }
            }
            if (kingRow != -1) break;
        }
        
        // 如果没找到将/帅（不应该发生），返回false
        if (kingRow == -1) return false;
        
        // 检查对方棋子是否能攻击到将/帅
        PieceColor opponentColor = (color == PieceColor.RED) ? PieceColor.BLACK : PieceColor.RED;
        for (int row = 0; row < 10; row++) {
            for (int col = 0; col < 9; col++) {
                Piece piece = board.getPiece(row, col);
                if (piece != null && piece.getColor() == opponentColor) {
                    List<int[]> moves = getValidMoves(board, piece);
                    for (int[] move : moves) {
                        if (move[0] == kingRow && move[1] == kingCol) {
                            return true;
                        }
                    }
                }
            }
        }
        
        return false;
    }
    
    private int minimax(ChessBoard board, int depth, int alpha, int beta, boolean isMaximizing, PieceColor aiColor) {
        // 超时检查：如果超出时间限制，立即返回当前评估
        if (System.currentTimeMillis() - startTime >= timeLimit) {
            return evaluateBoard(board, aiColor);
        }
        
        if (depth == 0) {
            return evaluateBoard(board, aiColor);
        }
        
        PieceColor currentColor = isMaximizing ? aiColor : (aiColor == PieceColor.RED ? PieceColor.BLACK : PieceColor.RED);
        List<Move> moves = getAllPossibleMoves(board, currentColor);
        
        if (moves.isEmpty()) {
            return isMaximizing ? -10000 : 10000;
        }
        
        if (isMaximizing) {
            int maxEval = Integer.MIN_VALUE;
            for (Move move : moves) {
                Piece captured = simulateMove(board, move);
                int eval = minimax(board, depth - 1, alpha, beta, false, aiColor);
                undoMove(board, move, captured);
                
                maxEval = Math.max(maxEval, eval);
                alpha = Math.max(alpha, eval);
                if (beta <= alpha) break;
            }
            return maxEval;
        } else {
            int minEval = Integer.MAX_VALUE;
            for (Move move : moves) {
                Piece captured = simulateMove(board, move);
                int eval = minimax(board, depth - 1, alpha, beta, true, aiColor);
                undoMove(board, move, captured);
                
                minEval = Math.min(minEval, eval);
                beta = Math.min(beta, eval);
                if (beta <= alpha) break;
            }
            return minEval;
        }
    }
    
    private int evaluateBoard(ChessBoard board, PieceColor aiColor) {
        int score = 0;
        
        for (int row = 0; row < 10; row++) {
            for (int col = 0; col < 9; col++) {
                Piece piece = board.getPiece(row, col);
                if (piece != null) {
                    int value = getPieceValue(piece);
                    if (piece.getColor() == aiColor) {
                        score += value;
                    } else {
                        score -= value;
                    }
                    
                    score += evaluatePiecePosition(piece, aiColor);
                }
            }
        }
        
        return score;
    }
    
    private int getPieceValue(Piece piece) {
        switch (piece.getType()) {
            case KING: return 10000;
            case ADVISOR: return 20;
            case ELEPHANT: return 20;
            case HORSE: return 40;
            case ROOK: return 90;
            case CANNON: return 45;
            case PAWN: return 10;
            default: return 0;
        }
    }
    
    private int evaluatePiecePosition(Piece piece, PieceColor aiColor) {
        int score = 0;
        int row = piece.getRow();
        int col = piece.getCol();
        
        // 中心位置加分
        if (col >= 3 && col <= 5) {
            score += 5;
        }
        
        // 过河的兵/卒加分 - 基于实际位置而非颜色
        // 上半区的兵走到row>=5算过河，下半区的兵走到row<=4算过河
        if (piece.getType() == PieceType.PAWN) {
            // 根据兵的起始位置（初始行）判断
            // 如果兵当前在row <= 4（上半区），向前走到row >= 5算过河
            // 如果兵当前在row >= 5（下半区），向前走到row <= 4算过河
            // 简化判断：直接看兵是否跨越了中线
            boolean isFromUpper = (piece.getColor() == PieceColor.RED && aiColor == PieceColor.RED) ||
                                 (piece.getColor() == PieceColor.BLACK && aiColor == PieceColor.BLACK);
            // 由于不知道初始位置，使用当前位置：在上半区且已向下移动，或在下半区且已向上移动
            if ((row <= 4 && row >= 1) || (row >= 5 && row <= 8)) {
                // 兵已经移动过（不在初始行row 3或6），认为已过河或正在过河
                score += 20;
            }
        }
        
        return piece.getColor() == aiColor ? score : -score;
    }
}