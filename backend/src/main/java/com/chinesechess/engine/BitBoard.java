package com.chinesechess.engine;

import com.chinesechess.engine.constants.MoveTables;
import com.chinesechess.model.PieceColor;
import com.chinesechess.model.PieceType;

import java.util.ArrayList;
import java.util.List;

/**
 * 一维棋盘实现（BitBoard）
 * 
 * 布局：16x16数组，中心9x10为有效区域
 * - 有效区域索引：0x11 (17) 到 0x99 (153)
 * - 边界：哨兵值 SENTINEL (0xFF)
 * 
 * 坐标转换：
 * - 二维(row, col) → 一维: (row + 1) * 16 + (col + 1)
 * - 一维 → 二维row: pos / 16 - 1, col: pos % 16 - 1
 */
public class BitBoard {
    
    // 棋盘数组（256字节）
    private final byte[] board;
    
    // 红方和黑方的王位置（缓存，加速将军检测）
    private int redKingPos = -1;
    private int blackKingPos = -1;
    
    // Zobrist哈希值（当前局面）
    private long zobristHash = 0;
    
    // 走法列表（临时存储，避免频繁创建）
    private final List<Move> moveList = new ArrayList<>(128);
    
    public BitBoard() {
        this.board = new byte[256];
        initializeBoard();
    }
    
    /**
     * 创建空棋盘（用于从外部数据初始化）
     * @param empty 如果为true，创建空棋盘（只有边界哨兵）
     */
    public BitBoard(boolean empty) {
        this.board = new byte[256];
        if (empty) {
            initializeEmptyBoard();
        } else {
            initializeBoard();
        }
    }
    
    /**
     * 初始化空棋盘（只有边界哨兵）
     */
    private void initializeEmptyBoard() {
        // 初始化边界哨兵
        for (int i = 0; i < 256; i++) {
            int row = i / 16;
            int col = i % 16;
            if (row == 0 || row == 11 || col == 0 || col == 10) {
                board[i] = MoveTables.SENTINEL;
            } else {
                board[i] = MoveTables.EMPTY;
            }
        }
        redKingPos = -1;
        blackKingPos = -1;
        zobristHash = 0;
    }
    
    /**
     * 重新计算状态（Zobrist哈希和王的位置）
     */
    public void recomputeState() {
        redKingPos = -1;
        blackKingPos = -1;
        
        for (int pos = MoveTables.VALID_START; pos <= MoveTables.VALID_END; pos++) {
            byte piece = board[pos];
            if (piece == MoveTables.KING_RED) {
                redKingPos = pos;
            } else if (piece == MoveTables.KING_BLACK) {
                blackKingPos = pos;
            }
        }
        
        computeZobristHash();
    }
    
    /**
     * 从二维棋盘初始化
     */
    public static BitBoard from2DBoard(byte[][] board2d) {
        BitBoard bb = new BitBoard();
        for (int row = 0; row < 10; row++) {
            for (int col = 0; col < 9; col++) {
                int pos = pos(row, col);
                bb.board[pos] = board2d[row][col];
                
                // 缓存王的位置
                if (board2d[row][col] == MoveTables.KING_RED) {
                    bb.redKingPos = pos;
                } else if (board2d[row][col] == MoveTables.KING_BLACK) {
                    bb.blackKingPos = pos;
                }
            }
        }
        bb.computeZobristHash();
        return bb;
    }
    
    /**
     * 坐标转换：二维 → 一维
     */
    public static int pos(int row, int col) {
        return (row + 1) * 16 + (col + 1);
    }
    
    /**
     * 坐标转换：一维 → 二维row
     */
    public static int row(int pos) {
        return pos / 16 - 1;
    }
    
    /**
     * 坐标转换：一维 → 二维col
     */
    public static int col(int pos) {
        return pos % 16 - 1;
    }
    
    /**
     * 判断是否为红方棋子
     */
    public static boolean isRed(byte piece) {
        return piece != 0 && (piece & 0x08) == 0;
    }
    
    /**
     * 判断是否为黑方棋子
     */
    public static boolean isBlack(byte piece) {
        return (piece & 0x08) != 0;
    }
    
    /**
     * 获取棋子类型（去除颜色位）
     */
    public static int getType(byte piece) {
        return piece & 0x07;
    }
    
    /**
     * 获取棋子颜色
     */
    public static PieceColor getColor(byte piece) {
        return isRed(piece) ? PieceColor.RED : PieceColor.BLACK;
    }
    
    /**
     * 初始化棋盘（标准开局）
     */
    private void initializeBoard() {
        // 初始化边界哨兵
        for (int i = 0; i < 256; i++) {
            int row = i / 16;
            int col = i % 16;
            if (row == 0 || row == 11 || col == 0 || col == 10) {
                board[i] = MoveTables.SENTINEL;
            } else {
                board[i] = MoveTables.EMPTY;
            }
        }
        
        // 放置红方棋子（下方）
        placePiece(0, 0, MoveTables.ROOK_RED);
        placePiece(0, 1, MoveTables.HORSE_RED);
        placePiece(0, 2, MoveTables.ELEPHANT_RED);
        placePiece(0, 3, MoveTables.ADVISOR_RED);
        placePiece(0, 4, MoveTables.KING_RED);
        redKingPos = pos(0, 4);
        placePiece(0, 5, MoveTables.ADVISOR_RED);
        placePiece(0, 6, MoveTables.ELEPHANT_RED);
        placePiece(0, 7, MoveTables.HORSE_RED);
        placePiece(0, 8, MoveTables.ROOK_RED);
        placePiece(2, 1, MoveTables.CANNON_RED);
        placePiece(2, 7, MoveTables.CANNON_RED);
        placePiece(3, 0, MoveTables.PAWN_RED);
        placePiece(3, 2, MoveTables.PAWN_RED);
        placePiece(3, 4, MoveTables.PAWN_RED);
        placePiece(3, 6, MoveTables.PAWN_RED);
        placePiece(3, 8, MoveTables.PAWN_RED);
        
        // 放置黑方棋子（上方）
        placePiece(9, 0, MoveTables.ROOK_BLACK);
        placePiece(9, 1, MoveTables.HORSE_BLACK);
        placePiece(9, 2, MoveTables.ELEPHANT_BLACK);
        placePiece(9, 3, MoveTables.ADVISOR_BLACK);
        placePiece(9, 4, MoveTables.KING_BLACK);
        blackKingPos = pos(9, 4);
        placePiece(9, 5, MoveTables.ADVISOR_BLACK);
        placePiece(9, 6, MoveTables.ELEPHANT_BLACK);
        placePiece(9, 7, MoveTables.HORSE_BLACK);
        placePiece(9, 8, MoveTables.ROOK_BLACK);
        placePiece(7, 1, MoveTables.CANNON_BLACK);
        placePiece(7, 7, MoveTables.CANNON_BLACK);
        placePiece(6, 0, MoveTables.PAWN_BLACK);
        placePiece(6, 2, MoveTables.PAWN_BLACK);
        placePiece(6, 4, MoveTables.PAWN_BLACK);
        placePiece(6, 6, MoveTables.PAWN_BLACK);
        placePiece(6, 8, MoveTables.PAWN_BLACK);
        
        computeZobristHash();
    }
    
    private void placePiece(int row, int col, byte piece) {
        board[pos(row, col)] = piece;
    }
    
    /**
     * 获取指定位置的棋子
     */
    public byte getPiece(int pos) {
        return board[pos];
    }
    
    /**
     * 设置指定位置的棋子（内部使用）
     */
    public void setPiece(int pos, byte piece) {
        board[pos] = piece;
    }
    
    /**
     * 获取王的位置
     */
    public int getKingPos(PieceColor color) {
        return (color == PieceColor.RED) ? redKingPos : blackKingPos;
    }
    
    /**
     * 生成所有合法走法
     * @param color 当前方颜色
     * @return 走法列表
     */
    public List<Move> generateMoves(PieceColor color) {
        moveList.clear();
        
        for (int pos = MoveTables.VALID_START; pos <= MoveTables.VALID_END; pos++) {
            byte piece = board[pos];
            // 跳过空位和边界哨兵
            if (piece == MoveTables.EMPTY || piece == MoveTables.SENTINEL) continue;
            
            boolean isPieceRed = isRed(piece);
            if ((color == PieceColor.RED && !isPieceRed) || 
                (color == PieceColor.BLACK && isPieceRed)) {
                continue;
            }
            
            generatePieceMoves(pos, piece, color);
        }
        
        return new ArrayList<>(moveList);
    }
    
    /**
     * 生成指定棋子的走法
     */
    private void generatePieceMoves(int from, byte piece, PieceColor color) {
        int type = getType(piece);
        
        switch (type) {
            case 1: // KING
                generateKingMoves(from);
                break;
            case 2: // ADVISOR
                generateAdvisorMoves(from);
                break;
            case 3: // ELEPHANT
                generateElephantMoves(from);
                break;
            case 4: // HORSE
                generateHorseMoves(from);
                break;
            case 5: // ROOK
                generateRookMoves(from);
                break;
            case 6: // CANNON
                generateCannonMoves(from);
                break;
            case 7: // PAWN
                generatePawnMoves(from, color);
                break;
        }
    }
    
    /**
     * 生成将/帅走法
     */
    private void generateKingMoves(int from) {
        short[] targets = MoveTables.KING_MOVES[from];
        if (targets == null) return;
        for (short to : targets) {
            if (to == 0) continue;
            byte targetPiece = board[to];
            if (targetPiece == MoveTables.EMPTY || isEnemy(targetPiece, from)) {
                moveList.add(new Move(from, to, board[from]));
            }
        }
    }
    
    /**
     * 生成士走法
     */
    private void generateAdvisorMoves(int from) {
        short[] targets = MoveTables.ADVISOR_MOVES[from];
        if (targets == null) return;
        for (short to : targets) {
            if (to == 0) continue;
            byte targetPiece = board[to];
            if (targetPiece == MoveTables.EMPTY || isEnemy(targetPiece, from)) {
                moveList.add(new Move(from, to, board[from]));
            }
        }
    }
    
    /**
     * 生成象走法
     */
    private void generateElephantMoves(int from) {
        short[][] moves = MoveTables.ELEPHANT_MOVES[from];
        if (moves == null) return;
        for (short[] move : moves) {
            if (move == null || move.length < 2) continue;
            short to = move[0];
            short block = move[1];
            
            // 检查塞象眼
            if (board[block] != MoveTables.EMPTY) continue;
            
            byte targetPiece = board[to];
            if (targetPiece == MoveTables.EMPTY || isEnemy(targetPiece, from)) {
                moveList.add(new Move(from, to, board[from]));
            }
        }
    }
    
    /**
     * 生成马走法
     */
    private void generateHorseMoves(int from) {
        short[][] moves = MoveTables.HORSE_MOVES[from];
        if (moves == null) return;
        for (short[] move : moves) {
            if (move == null || move.length < 2) continue;
            short to = move[0];
            short block = move[1];
            
            // 检查别马腿
            if (board[block] != MoveTables.EMPTY) continue;
            
            byte targetPiece = board[to];
            if (targetPiece == MoveTables.EMPTY || isEnemy(targetPiece, from)) {
                moveList.add(new Move(from, to, board[from]));
            }
        }
    }
    
    /**
     * 生成车走法（使用射线表）
     */
    private void generateRookMoves(int from) {
        short[] ray = MoveTables.ROOK_RAYS[from];
        if (ray == null || ray.length < 4) return;
        
        // 上方向
        generateSlidingMoves(from, ray[0], -16);
        // 下方向
        generateSlidingMoves(from, ray[1], 16);
        // 左方向
        generateSlidingMoves(from, ray[2], -1);
        // 右方向
        generateSlidingMoves(from, ray[3], 1);
    }
    
    /**
     * 生成滑动棋子走法（车、炮共用）
     */
    private void generateSlidingMoves(int from, short end, int delta) {
        int current = from;
        while (current != end) {
            current += delta;
            // 边界检查
            if (current < 0 || current >= board.length) break;
            byte targetPiece = board[current];
            
            if (targetPiece == MoveTables.EMPTY) {
                moveList.add(new Move(from, current, board[from]));
            } else {
                if (isEnemy(targetPiece, from)) {
                    moveList.add(new Move(from, current, board[from]));
                }
                break;  // 遇到障碍停止
            }
        }
    }
    
    /**
     * 生成炮走法
     */
    private void generateCannonMoves(int from) {
        // 上
        generateCannonDirection(from, -16);
        // 下
        generateCannonDirection(from, 16);
        // 左
        generateCannonDirection(from, -1);
        // 右
        generateCannonDirection(from, 1);
    }
    
    private void generateCannonDirection(int from, int delta) {
        int current = from;
        boolean foundBlock = false;
        
        while (true) {
            current += delta;
            // 边界检查必须在访问数组之前
            if (current < 0 || current >= board.length) break;
            byte piece = board[current];
            
            if (piece == MoveTables.SENTINEL) break;
            
            if (!foundBlock) {
                // 移动阶段
                if (piece == MoveTables.EMPTY) {
                    moveList.add(new Move(from, current, board[from]));
                } else {
                    foundBlock = true;  // 遇到炮架
                }
            } else {
                // 吃子阶段
                if (piece != MoveTables.EMPTY) {
                    if (isEnemy(piece, from)) {
                        moveList.add(new Move(from, current, board[from]));
                    }
                    break;  // 吃完停止
                }
            }
        }
    }
    
    /**
     * 生成兵/卒走法
     */
    private void generatePawnMoves(int from, PieceColor color) {
        short[][] moves = MoveTables.PAWN_MOVES[from];
        if (moves == null || moves.length < 2) return;
        short[] targets = (color == PieceColor.RED) ? moves[0] : moves[1];
        if (targets == null) return;
        
        for (short to : targets) {
            if (to == 0) continue;
            byte targetPiece = board[to];
            if (targetPiece == MoveTables.EMPTY || isEnemy(targetPiece, from)) {
                moveList.add(new Move(from, to, board[from]));
            }
        }
    }
    
    /**
     * 判断目标棋子是否为敌方
     */
    private boolean isEnemy(byte targetPiece, int from) {
        return (targetPiece != MoveTables.EMPTY) && 
               ((targetPiece & 0x08) != (board[from] & 0x08));
    }
    
    /**
     * 执行走法
     * @return 被吃掉的棋子（用于撤销）
     */
    public byte makeMove(Move move) {
        byte captured = board[move.to];
        
        // 更新Zobrist哈希
        updateZobrist(move.from, board[move.from]);
        if (captured != MoveTables.EMPTY) {
            updateZobrist(move.to, captured);
        }
        
        // 执行移动
        board[move.to] = board[move.from];
        board[move.from] = MoveTables.EMPTY;
        
        // 更新新位置的Zobrist
        updateZobrist(move.to, board[move.to]);
        
        // 更新王的位置缓存
        if (move.piece == MoveTables.KING_RED) {
            redKingPos = move.to;
        } else if (move.piece == MoveTables.KING_BLACK) {
            blackKingPos = move.to;
        }
        
        return captured;
    }
    
    /**
     * 撤销走法
     */
    public void unmakeMove(Move move, byte captured) {
        // 更新Zobrist
        updateZobrist(move.to, board[move.to]);
        
        // 恢复棋子
        board[move.from] = board[move.to];
        board[move.to] = captured;
        
        // 更新Zobrist
        updateZobrist(move.from, board[move.from]);
        if (captured != MoveTables.EMPTY) {
            updateZobrist(move.to, captured);
        }
        
        // 恢复王的位置缓存
        if (move.piece == MoveTables.KING_RED) {
            redKingPos = move.from;
        } else if (move.piece == MoveTables.KING_BLACK) {
            blackKingPos = move.from;
        }
    }
    
    /**
     * 检查是否被将军
     */
    public boolean isInCheck(PieceColor color) {
        int kingPos = (color == PieceColor.RED) ? redKingPos : blackKingPos;
        return isAttacked(kingPos, color);
    }
    
    /**
     * 检查指定位置是否被攻击
     */
    public boolean isAttacked(int pos, PieceColor defenderColor) {
        // 检查所有敌方棋子是否能攻击到pos
        for (int from = MoveTables.VALID_START; from <= MoveTables.VALID_END; from++) {
            byte piece = board[from];
            if (piece == MoveTables.EMPTY) continue;
            
            boolean isAttackerRed = isRed(piece);
            if ((defenderColor == PieceColor.RED && isAttackerRed) ||
                (defenderColor == PieceColor.BLACK && !isAttackerRed)) {
                continue;  // 跳过己方棋子
            }
            
            if (canAttack(from, pos)) {
                return true;
            }
        }
        return false;
    }
    
    /**
     * 检查from位置的棋子是否能攻击到to位置
     */
    private boolean canAttack(int from, int to) {
        byte piece = board[from];
        int type = getType(piece);
        
        switch (type) {
            case 1: // KING
                return canKingAttack(from, to);
            case 4: // HORSE
                return canHorseAttack(from, to);
            case 5: // ROOK
                return canRookAttack(from, to);
            case 6: // CANNON
                return canCannonAttack(from, to);
            case 7: // PAWN
                return canPawnAttack(from, to, getColor(piece));
            default:
                return false;
        }
    }
    
    private boolean canKingAttack(int from, int to) {
        // 将帅在同一列时直接对将
        if (col(from) == col(to)) {
            int min = Math.min(from, to);
            int max = Math.max(from, to);
            // 检查中间是否有棋子
            for (int p = min + 16; p < max; p += 16) {
                if (board[p] != MoveTables.EMPTY) return false;
            }
            return true;
        }
        // 正常走法检查
        short[] kingMoves = MoveTables.KING_MOVES[from];
        if (kingMoves != null) {
            for (short target : kingMoves) {
                if (target == to) return true;
            }
        }
        return false;
    }
    
    private boolean canHorseAttack(int from, int to) {
        short[][] moves = MoveTables.HORSE_MOVES[from];
        if (moves == null) return false;
        for (short[] move : moves) {
            if (move != null && move.length >= 2 && move[0] == to) {
                // 检查别马腿
                return board[move[1]] == MoveTables.EMPTY;
            }
        }
        return false;
    }
    
    private boolean canRookAttack(int from, int to) {
        if (row(from) != row(to) && col(from) != col(to)) return false;
        
        int delta = (row(from) == row(to)) ? 
            ((to > from) ? 1 : -1) : 
            ((to > from) ? 16 : -16);
        
        for (int p = from + delta; p != to; p += delta) {
            if (board[p] != MoveTables.EMPTY) return false;
        }
        return true;
    }
    
    private boolean canCannonAttack(int from, int to) {
        if (row(from) != row(to) && col(from) != col(to)) return false;
        
        int delta = (row(from) == row(to)) ? 
            ((to > from) ? 1 : -1) : 
            ((to > from) ? 16 : -16);
        
        int blockCount = 0;
        for (int p = from + delta; p != to; p += delta) {
            if (board[p] != MoveTables.EMPTY) {
                blockCount++;
                if (blockCount > 1) return false;
            }
        }
        return blockCount == 1;  // 必须有且只有一个炮架
    }
    
    private boolean canPawnAttack(int from, int to, PieceColor color) {
        short[][] moves = MoveTables.PAWN_MOVES[from];
        if (moves == null || moves.length < 2) return false;
        short[] targets = (color == PieceColor.RED) ? moves[0] : moves[1];
        if (targets == null) return false;
        for (short target : targets) {
            if (target == to) return true;
        }
        return false;
    }
    
    /**
     * 计算Zobrist哈希值
     */
    private void computeZobristHash() {
        zobristHash = 0;
        for (int pos = MoveTables.VALID_START; pos <= MoveTables.VALID_END; pos++) {
            byte piece = board[pos];
            if (piece != MoveTables.EMPTY) {
                // 将有符号byte转为无符号int（0-255）
                int pieceUnsigned = piece & 0xFF;
                zobristHash ^= MoveTables.ZOBRIST_KEYS[(pos << 4) | pieceUnsigned];
            }
        }
    }
    
    /**
     * 更新Zobrist哈希（增量更新）
     */
    private void updateZobrist(int pos, byte piece) {
        // 将有符号byte转为无符号int（0-255）
        int pieceUnsigned = piece & 0xFF;
        zobristHash ^= MoveTables.ZOBRIST_KEYS[(pos << 4) | pieceUnsigned];
    }
    
    /**
     * 获取当前局面的Zobrist哈希
     */
    public long getZobristHash() {
        return zobristHash;
    }
    
    /**
     * 获取内部棋盘数组（调试用）
     */
    public byte[] getBoardArray() {
        return board.clone();
    }
    
    /**
     * 复制棋盘
     */
    public BitBoard copy() {
        BitBoard copy = new BitBoard();
        System.arraycopy(board, 0, copy.board, 0, 256);
        copy.redKingPos = redKingPos;
        copy.blackKingPos = blackKingPos;
        copy.zobristHash = zobristHash;
        return copy;
    }
    
    /**
     * 走法类（内部使用）
     */
    public static class Move {
        public final int from;
        public final int to;
        public final byte piece;
        public byte captured;
        
        public Move(int from, int to, byte piece) {
            this.from = from;
            this.to = to;
            this.piece = piece;
            this.captured = MoveTables.EMPTY;
        }
        
        @Override
        public String toString() {
            return String.format("Move(%d->%d, piece=%d)", from, to, piece);
        }
    }
}
