package com.chinesechess.engine;

import com.chinesechess.engine.config.SearchConfig;
import com.chinesechess.engine.config.SearchProfile;
import com.chinesechess.engine.constants.MoveTables;
import com.chinesechess.model.PieceColor;
import com.chinesechess.model.PieceType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * 搜索引擎
 * 实现Minimax + Alpha-Beta剪枝 + 置换表 + 历史启发
 */
@Slf4j
@Component
public class SearchEngine {
    private static final int REPETITION_FORBIDDEN_THRESHOLD = 2;
    
    @Autowired
    private SearchConfig config;
    
    @Autowired
    private TranspositionTable transpositionTable;
    
    @Autowired
    private HistoryHeuristic historyHeuristic;
    
    // 搜索统计
    private long startTime;
    private long timeLimit;
    private int nodesSearched;
    private int currentDepth;
    private int maxDepthReached;
    private int currentSearchDepth;  // 当前迭代深度
    private SearchProfile activeProfile;
    private int consecutiveStableRootMoveCount;
    
    // 最佳走法
    private Move bestMove;
    private int bestScore;
    
    // 走法缓存（避免频繁创建列表）
    private final List<BitBoard.Move> moveBuffer = new ArrayList<>(256);
    private final List<PositionRecord> positionHistory = new ArrayList<>(256);
    
    // 吃子价值表（MVV-LVA）
    private static final int[] MVV_VALUE = {0, 10000, 20, 20, 40, 90, 45, 10};
    private static final int[] THREAT_VALUE = {0, 0, 20, 20, 40, 90, 45, 10};
    private static final int[] FILE_CONTROL_BONUS = {0, 2, 4, 6, 8, 6, 4, 2, 0};
    private static final int[] ADVANCE_BONUS_RED = {0, 2, 4, 6, 10, 16, 22, 28, 34, 40};
    private static final int[] ADVANCE_BONUS_BLACK = {40, 34, 28, 22, 16, 10, 6, 4, 2, 0};
    private static final int[][] PAWN_PST = {
        {0, 0, 2, 4, 6, 4, 2, 0, 0},
        {0, 1, 3, 5, 7, 5, 3, 1, 0},
        {1, 2, 4, 6, 8, 6, 4, 2, 1},
        {2, 4, 6, 8, 10, 8, 6, 4, 2},
        {4, 6, 8, 12, 16, 12, 8, 6, 4},
        {6, 8, 10, 14, 18, 14, 10, 8, 6},
        {8, 10, 12, 16, 20, 16, 12, 10, 8},
        {10, 12, 14, 18, 22, 18, 14, 12, 10},
        {12, 14, 16, 20, 24, 20, 16, 14, 12},
        {14, 16, 18, 22, 26, 22, 18, 16, 14}
    };
    private static final int[][] HORSE_PST = {
        {4, 8, 10, 12, 12, 12, 10, 8, 4},
        {8, 12, 16, 18, 18, 18, 16, 12, 8},
        {10, 16, 20, 22, 24, 22, 20, 16, 10},
        {12, 18, 22, 26, 28, 26, 22, 18, 12},
        {12, 18, 24, 28, 30, 28, 24, 18, 12},
        {12, 18, 24, 28, 30, 28, 24, 18, 12},
        {12, 18, 22, 26, 28, 26, 22, 18, 12},
        {10, 16, 20, 22, 24, 22, 20, 16, 10},
        {8, 12, 16, 18, 18, 18, 16, 12, 8},
        {4, 8, 10, 12, 12, 12, 10, 8, 4}
    };
    private static final int[][] ROOK_PST = {
        {8, 10, 12, 14, 16, 14, 12, 10, 8},
        {10, 12, 14, 16, 18, 16, 14, 12, 10},
        {12, 14, 16, 18, 20, 18, 16, 14, 12},
        {14, 16, 18, 20, 22, 20, 18, 16, 14},
        {14, 16, 18, 22, 26, 22, 18, 16, 14},
        {14, 16, 18, 22, 26, 22, 18, 16, 14},
        {14, 16, 18, 20, 22, 20, 18, 16, 14},
        {12, 14, 16, 18, 20, 18, 16, 14, 12},
        {10, 12, 14, 16, 18, 16, 14, 12, 10},
        {8, 10, 12, 14, 16, 14, 12, 10, 8}
    };
    private static final int[][] CANNON_PST = {
        {6, 8, 10, 12, 12, 12, 10, 8, 6},
        {8, 10, 12, 14, 16, 14, 12, 10, 8},
        {10, 12, 14, 18, 20, 18, 14, 12, 10},
        {10, 12, 16, 20, 22, 20, 16, 12, 10},
        {8, 10, 14, 18, 22, 18, 14, 10, 8},
        {8, 10, 14, 18, 22, 18, 14, 10, 8},
        {10, 12, 16, 20, 22, 20, 16, 12, 10},
        {10, 12, 14, 18, 20, 18, 14, 12, 10},
        {8, 10, 12, 14, 16, 14, 12, 10, 8},
        {6, 8, 10, 12, 12, 12, 10, 8, 6}
    };
    private static final int[][] KING_PST = {
        {0, 0, 0, 10, 14, 10, 0, 0, 0},
        {0, 0, 0, 12, 16, 12, 0, 0, 0},
        {0, 0, 0, 10, 14, 10, 0, 0, 0},
        {0, 0, 0, 4, 8, 4, 0, 0, 0},
        {0, 0, 0, 2, 6, 2, 0, 0, 0},
        {0, 0, 0, 0, 4, 0, 0, 0, 0},
        {0, 0, 0, -2, 0, -2, 0, 0, 0},
        {0, 0, 0, -4, -2, -4, 0, 0, 0},
        {0, 0, 0, -6, -4, -6, 0, 0, 0},
        {0, 0, 0, -8, -6, -8, 0, 0, 0}
    };
    
    public static class SearchResult {
        public final int from;
        public final int to;
        public final int score;
        public final int depth;
        public final long nodes;
        public final long timeMs;
        public final String pvLine;  // 主变线
        
        public SearchResult(int from, int to, int score, int depth, long nodes, long timeMs, String pvLine) {
            this.from = from;
            this.to = to;
            this.score = score;
            this.depth = depth;
            this.nodes = nodes;
            this.timeMs = timeMs;
            this.pvLine = pvLine;
        }
    }

    public static class HistoryMove {
        public final int from;
        public final int to;

        public HistoryMove(int from, int to) {
            this.from = from;
            this.to = to;
        }
    }

    private static class PositionRecord {
        final long hash;
        final PieceColor mover;
        final boolean givesCheck;
        final Set<Integer> chasedTargets;

        PositionRecord(long hash, PieceColor mover, boolean givesCheck, Set<Integer> chasedTargets) {
            this.hash = hash;
            this.mover = mover;
            this.givesCheck = givesCheck;
            this.chasedTargets = chasedTargets;
        }
    }
    
    /**
     * 搜索最佳走法
     * @param board 当前棋盘
     * @param aiColor AI颜色
     * @param timeLimitMs 时间限制（毫秒）
     * @return 搜索结果
     */
    public SearchResult search(BitBoard board, PieceColor aiColor, long timeLimitMs) {
        return search(board, aiColor, timeLimitMs, Collections.emptyList());
    }

    public SearchResult search(BitBoard board, PieceColor aiColor, long timeLimitMs, List<HistoryMove> historyMoves) {
        return search(board, aiColor, timeLimitMs, SearchProfile.forDifficulty((int) (timeLimitMs / 1000L)), historyMoves);
    }

    public SearchResult search(BitBoard board, PieceColor aiColor, long timeLimitMs, SearchProfile searchProfile, List<HistoryMove> historyMoves) {
        this.startTime = System.currentTimeMillis();
        this.timeLimit = timeLimitMs;
        this.nodesSearched = 0;
        this.currentDepth = 0;
        this.maxDepthReached = 0;
        this.bestMove = null;
        this.bestScore = Integer.MIN_VALUE;
        this.activeProfile = searchProfile;
        this.consecutiveStableRootMoveCount = 0;
        rebuildPositionHistory(historyMoves);
        transpositionTable.newSearch();
        
        // 清空统计
        transpositionTable.resetStats();
        
        // 获取所有合法走法
        moveBuffer.clear();
        moveBuffer.addAll(generateLegalMoves(board, aiColor, true));
        
        if (moveBuffer.isEmpty()) {
            log.warn("AI没有可用走法");
            return null;
        }
        
        log.info("开始搜索: aiColor={}, timeLimit={}ms, maxDepth={}, profile={}", aiColor, timeLimitMs, config.getMaxDepth(), activeProfile.name());
        
        // 迭代加深搜索
        if (config.isEnableIterativeDeepening()) {
            for (int depth = 1; depth <= config.getMaxDepth(); depth++) {
                currentSearchDepth = depth;
                int currentBestScore = Integer.MIN_VALUE;
                Move currentBestMove = null;
                int previousBestMoveCode = bestMove != null ? encodeMove(bestMove.from, bestMove.to) : 0;
                long depthBudget = Math.max(1L, (long) (timeLimitMs * activeProfile.timeBudgetRatio()));
                int searchedRootMoves = 0;
                
                log.info("开始搜索深度: {}, 已用时间: {}ms, 限制: {}ms, 走法数={}", 
                    depth, System.currentTimeMillis() - startTime, timeLimit, moveBuffer.size());
                
                // 按历史启发排序
                sortMoves(board, moveBuffer, aiColor, null);

                for (BitBoard.Move move : moveBuffer) {
                    // 检查超时
                    if (isTimeUp()) {
                        log.debug("深度 {} 超时中断", depth);
                        break;
                    }
                    
                    byte captured = board.makeMove(move);
                    boolean useRootFullWindow = searchedRootMoves < activeProfile.rootFullWindowMoves()
                        || currentBestScore == Integer.MIN_VALUE
                        || !activeProfile.enableRootZeroWindowSearch();
                    int score;
                    if (useRootFullWindow) {
                        score = -negamax(board, depth - 1, Integer.MIN_VALUE + 1, Integer.MAX_VALUE,
                            oppositeColor(aiColor));
                    } else {
                        score = -negamax(board, depth - 1, -currentBestScore - 1, -currentBestScore,
                            oppositeColor(aiColor));
                        if (score > currentBestScore) {
                            score = -negamax(board, depth - 1, Integer.MIN_VALUE + 1, Integer.MAX_VALUE,
                                oppositeColor(aiColor));
                        }
                    }
                    board.unmakeMove(move, captured);
                    searchedRootMoves++;
                    
                    if (isTimeUp()) {
                        log.debug("深度 {} 完成某个走法后超时", depth);
                        break;
                    }
                    
                    if (score > currentBestScore) {
                        currentBestScore = score;
                        currentBestMove = new Move(move.from, move.to, score);
                    }
                }
                
                // 记录当前深度的最佳走法
                if (!isTimeUp() && currentBestMove != null) {
                    bestMove = currentBestMove;
                    bestScore = currentBestScore;
                    maxDepthReached = depth;
                    
                    long elapsed = System.currentTimeMillis() - startTime;
                    log.info("深度 {} 完成，分数: {}，用时: {}ms", depth, bestScore, elapsed);
                } else {
                    log.debug("深度 {} 未完成，isTimeUp={}, currentBestMove={}", 
                        depth, isTimeUp(), currentBestMove);
                    break;
                }
                
                // 如果已经找到必胜/必败（分数绝对值接近将死分数），或时间快用完，停止迭代
                long elapsed = System.currentTimeMillis() - startTime;
                int currentBestMoveCode = bestMove != null ? encodeMove(bestMove.from, bestMove.to) : 0;
                boolean sameBestMoveAsPreviousDepth = previousBestMoveCode != 0 && previousBestMoveCode == currentBestMoveCode;
                boolean scoreStayedStable = Math.abs(bestScore - currentBestScore) <= 12;

                if (sameBestMoveAsPreviousDepth && scoreStayedStable) {
                    consecutiveStableRootMoveCount++;
                } else {
                    consecutiveStableRootMoveCount = 0;
                }

                boolean stableBestMove = activeProfile.enableRootMoveStabilityStop()
                    && depth >= 4
                    && consecutiveStableRootMoveCount >= 2
                    && elapsed > timeLimitMs * 0.8;

                log.info("检查是否继续: depth={}, score={}, |score|={}, elapsed={}ms, budget={}ms", 
                    depth, bestScore, Math.abs(bestScore), elapsed, depthBudget);
                if (Math.abs(bestScore) > 28000 || elapsed > depthBudget || stableBestMove) {
                    log.info("达到停止条件: score={}, elapsed={}ms, 原因={}", 
                        bestScore, elapsed,
                        Math.abs(bestScore) > 28000 ? "找到将死局面" : (stableBestMove ? "根节点最佳着稳定" : "时间限制"));
                    break;
                }
            }
        } else {
            // 固定深度搜索
            currentSearchDepth = config.getMaxDepth();
            sortMoves(board, moveBuffer, aiColor, null);

            for (BitBoard.Move move : moveBuffer) {
                byte captured = board.makeMove(move);
                int score = -negamax(board, currentSearchDepth - 1, Integer.MIN_VALUE + 1, Integer.MAX_VALUE, 
                                    oppositeColor(aiColor));
                board.unmakeMove(move, captured);
                
                if (score > bestScore) {
                    bestScore = score;
                    bestMove = new Move(move.from, move.to, score);
                }
            }
            maxDepthReached = currentSearchDepth;
        }
        
        long totalTime = System.currentTimeMillis() - startTime;
        
        // 输出统计
        log.info("搜索完成: aiColor={}, 最大深度={}, 节点数={}, 用时={}ms, bestMove={}",
                aiColor, maxDepthReached, nodesSearched, totalTime, 
                bestMove != null ? String.format("(%d,%d)->(%d,%d)", 
                    BitBoard.row(bestMove.from), BitBoard.col(bestMove.from),
                    BitBoard.row(bestMove.to), BitBoard.col(bestMove.to)) : "null");
        
        // 衰减历史表
        if (config.isEnableHistoryHeuristic()) {
            historyHeuristic.decay();
        }
        
        if (bestMove == null && !moveBuffer.isEmpty()) {
            // 如果没有完成任何深度，使用第一步行
            BitBoard.Move firstMove = moveBuffer.get(0);
            bestMove = new Move(firstMove.from, firstMove.to, 0);
        }
        
        return bestMove != null ? new SearchResult(
            bestMove.from, 
            bestMove.to, 
            bestScore, 
            maxDepthReached, 
            nodesSearched, 
            totalTime,
            getPVLine(board, maxDepthReached)
        ) : null;
    }
    
    /**
     * Negamax搜索（带Alpha-Beta剪枝）
     */
    private int negamax(BitBoard board, int depth, int alpha, int beta, PieceColor color) {
        nodesSearched++;
        currentDepth++;
        
        // 超时检查
        if (isTimeUp()) {
            currentDepth--;
            return evaluate(board, color);
        }
        
        // 获取Zobrist哈希
        long hash = board.getZobristHash();
        
        // 置换表查询
        TranspositionTable.TTEntry ttEntry = null;
        if (config.isEnableTranspositionTable()) {
            ttEntry = transpositionTable.probe(hash, depth);
            if (ttEntry != null) {
                if (ttEntry.flag == TranspositionTable.EXACT) {
                    currentDepth--;
                    return ttEntry.score;
                } else if (ttEntry.flag == TranspositionTable.LOWER && ttEntry.score >= beta) {
                    currentDepth--;
                    return ttEntry.score;
                } else if (ttEntry.flag == TranspositionTable.UPPER && ttEntry.score <= alpha) {
                    currentDepth--;
                    return ttEntry.score;
                }
            }
        }
        
        // 到达深度限制，进入静态搜索
        if (depth <= 0) {
            int score;
            if (config.isEnableQuiescenceSearch()) {
                score = quiescence(board, alpha, beta, color);
            } else {
                score = evaluate(board, color);
            }
            currentDepth--;
            return score;
        }
        
        // 生成走法
         List<BitBoard.Move> moves = generateLegalMoves(board, color, false);
        
        // 无走法：被将死或逼和
        if (moves.isEmpty()) {
            currentDepth--;
            if (board.isInCheck(color)) {
                return -30000 + currentDepth;  // 被将死，优先选择长将
            } else {
                return 0;  // 逼和
            }
        }
        
        // 走法排序
        sortMoves(board, moves, color, ttEntry);

        int originalAlpha = alpha;
        BitBoard.Move bestMoveInNode = null;
        boolean searchedPrincipalMove = false;
        
        for (BitBoard.Move move : moves) {
            byte captured = board.makeMove(move);

            int score;
            if (!searchedPrincipalMove) {
                score = -negamax(board, depth - 1, -beta, -alpha, oppositeColor(color));
                searchedPrincipalMove = true;
            } else {
                // PVS: 非主变着先用零窗口试探，只有可能改写 alpha 时再全窗口重搜。
                score = -negamax(board, depth - 1, -alpha - 1, -alpha, oppositeColor(color));
                if (score > alpha && score < beta) {
                    score = -negamax(board, depth - 1, -beta, -alpha, oppositeColor(color));
                }
            }

            board.unmakeMove(move, captured);
            
            if (score >= beta) {
                // Beta剪断
                if (config.isEnableHistoryHeuristic() && captured == MoveTables.EMPTY) {
                    historyHeuristic.update(color, move.from, move.to, depth);
                }
                
                if (config.isEnableTranspositionTable()) {
                    transpositionTable.store(hash, depth, TranspositionTable.LOWER, beta, 
                                            encodeMove(move.from, move.to));
                }
                
                currentDepth--;
                return beta;
            }
            
            if (score > alpha) {
                alpha = score;
                bestMoveInNode = move;
            }
        }
        
        // 存入置换表
        if (config.isEnableTranspositionTable()) {
            byte flag = (alpha > originalAlpha) ? TranspositionTable.EXACT : TranspositionTable.UPPER;
            int moveCode = (bestMoveInNode != null) ? 
                encodeMove(bestMoveInNode.from, bestMoveInNode.to) : 0;
            transpositionTable.store(hash, depth, flag, alpha, moveCode);
        }
        
        currentDepth--;
        return alpha;
    }
    
    /**
     * 静态搜索（解决水平线效应）
     */
    private int quiescence(BitBoard board, int alpha, int beta, PieceColor color) {
        nodesSearched++;
        
        // 超时检查
        if (isTimeUp()) {
            return evaluate(board, color);
        }
        
        int standPat = evaluate(board, color);
        
        if (standPat >= beta) {
            return beta;
        }
        if (alpha < standPat) {
            alpha = standPat;
        }
        
        // 生成吃子走法
        List<BitBoard.Move> captureMoves = new ArrayList<>();
        for (BitBoard.Move move : board.generateMoves(color)) {
            byte targetPiece = board.getPiece(move.to);
            if (targetPiece != MoveTables.EMPTY) {
                byte captured = board.makeMove(move);
                if (board.isInCheck(color)) {
                    board.unmakeMove(move, captured);
                    continue;
                }
                board.unmakeMove(move, captured);

                // Delta剪枝：如果吃子后的局面评估 + 被吃子价值 < alpha，跳过
                int targetValue = MVV_VALUE[BitBoard.getType(targetPiece)];
                if (standPat + targetValue + 200 < alpha) {
                    continue;  // Delta剪枝
                }
                if (isClearlyLosingCapture(board, move, color)) {
                    continue;
                }
                captureMoves.add(move);
            }
        }
        
        // 按MVV-LVA排序吃子走法
        if (config.isEnableMvvLva()) {
            captureMoves.sort((a, b) -> {
                int scoreA = getMvvLvaScore(board, a);
                int scoreB = getMvvLvaScore(board, b);
                return Integer.compare(scoreB, scoreA);
            });
        }
        
        for (BitBoard.Move move : captureMoves) {
            byte captured = board.makeMove(move);
            int score = -quiescence(board, -beta, -alpha, oppositeColor(color));
            board.unmakeMove(move, captured);
            
            if (score >= beta) {
                return beta;
            }
            if (score > alpha) {
                alpha = score;
            }
        }
        
        return alpha;
    }

    /**
     * 生成合法走法：过滤掉走完后己方仍被将军的伪合法着法。
     */
    private List<BitBoard.Move> generateLegalMoves(BitBoard board, PieceColor color, boolean applyRepetitionRule) {
        List<BitBoard.Move> pseudoMoves = board.generateMoves(color);
        List<BitBoard.Move> legalMoves = new ArrayList<>(pseudoMoves.size());

        for (BitBoard.Move move : pseudoMoves) {
            byte captured = board.makeMove(move);
            boolean legal = !board.isInCheck(color);

            if (legal && applyRepetitionRule) {
                legal = !isForbiddenRepetitionMove(board, color);
            }

            board.unmakeMove(move, captured);

            if (legal) {
                legalMoves.add(move);
            }
        }

        return legalMoves;
    }
    
    /**
     * 走法排序（关键优化）
     */
    private void sortMoves(BitBoard board, List<BitBoard.Move> moves, PieceColor color, TranspositionTable.TTEntry ttEntry) {
        moves.sort((a, b) -> {
            int scoreA = getMoveScore(board, a, color, ttEntry);
            int scoreB = getMoveScore(board, b, color, ttEntry);
            return Integer.compare(scoreB, scoreA);
        });
    }

    /**
     * 计算走法得分（用于排序）
     */
    private int getMoveScore(BitBoard board, BitBoard.Move move, PieceColor color, TranspositionTable.TTEntry ttEntry) {
        int score = 0;

        // 1. 置换表走法（最高优先级）
        if (ttEntry != null && ttEntry.bestMove == encodeMove(move.from, move.to)) {
            score += 1000000;
        }

        byte targetPiece = board.getPiece(move.to);

        // 2. 吃子走法（MVV-LVA）
        if (targetPiece != MoveTables.EMPTY) {
            score += getMvvLvaScore(board, move);
            score += getCapturePressureScore(board, move, color);
        }

        // 3. 历史启发分数
        if (config.isEnableHistoryHeuristic()) {
            score += (int) historyHeuristic.getScore(color, move.from, move.to) / 100;
        }

        score += getPositionalMoveOrderingScore(board, move, color);

        return score;
    }
    
    /**
     * MVV-LVA评分（Most Valuable Victim - Least Valuable Aggressor）
     */
    private int getMvvLvaScore(BitBoard board, BitBoard.Move move) {
        byte attacker = move.piece;
        byte victim = board.getPiece(move.to);
        
        if (victim == MoveTables.EMPTY) return 0;
        
        int victimValue = MVV_VALUE[BitBoard.getType(victim)];
        int attackerValue = MVV_VALUE[BitBoard.getType(attacker)];
        
        // 被吃子价值 * 100 - 攻击者价值（确保吃大将优先）
        return victimValue * 100 - attackerValue;
    }

    private int getCapturePressureScore(BitBoard board, BitBoard.Move move, PieceColor color) {
        byte victim = board.getPiece(move.to);
        if (victim == MoveTables.EMPTY) {
            return 0;
        }

        int victimValue = THREAT_VALUE[BitBoard.getType(victim)];
        int attackerValue = THREAT_VALUE[BitBoard.getType(move.piece)];
        byte captured = board.makeMove(move);
        PieceColor opponentColor = oppositeColor(color);
        int attackers = countAttackers(board, move.to, opponentColor);
        int defenders = countAttackers(board, move.to, color);
        int leastRecaptureValue = getLeastValuableAttacker(board, move.to, opponentColor);
        boolean givesCheck = board.isInCheck(opponentColor);
        board.unmakeMove(move, captured);

        if (givesCheck) {
            return 40;
        }
        if (attackers == 0) {
            return victimValue * 4;
        }

        int score = victimValue * 2 - attackerValue;
        if (defenders == 0) {
            score -= attackerValue * 6;
        } else if (attackers > defenders) {
            score -= attackerValue * 3;
        }

        if (leastRecaptureValue > 0 && leastRecaptureValue < attackerValue) {
            score -= (attackerValue - leastRecaptureValue) * 2;
        }

        return score;
    }

    private boolean isClearlyLosingCapture(BitBoard board, BitBoard.Move move, PieceColor color) {
        byte victim = board.getPiece(move.to);
        if (victim == MoveTables.EMPTY) {
            return false;
        }

        int victimValue = THREAT_VALUE[BitBoard.getType(victim)];
        int attackerValue = THREAT_VALUE[BitBoard.getType(move.piece)];
        if (attackerValue <= victimValue) {
            return false;
        }

        byte captured = board.makeMove(move);
        PieceColor opponentColor = oppositeColor(color);
        int attackers = countAttackers(board, move.to, opponentColor);
        int defenders = countAttackers(board, move.to, color);
        int leastRecaptureValue = getLeastValuableAttacker(board, move.to, opponentColor);
        boolean givesCheck = board.isInCheck(opponentColor);
        board.unmakeMove(move, captured);

        if (givesCheck || attackers == 0) {
            return false;
        }

        if (defenders == 0) {
            return true;
        }

        return attackers > defenders && leastRecaptureValue > 0 && leastRecaptureValue <= attackerValue;
    }
    
    /**
     * 局面评估函数
     */
    private int evaluate(BitBoard board, PieceColor color) {
        int score = 0;
        int remainingMajorPieces = 0;
        int redPawnCount = 0;
        int blackPawnCount = 0;
        
        for (int pos = MoveTables.VALID_START; pos <= MoveTables.VALID_END; pos++) {
            byte piece = board.getPiece(pos);
            if (piece == MoveTables.EMPTY || piece == MoveTables.SENTINEL) {
                continue;
            }
            
            int type = BitBoard.getType(piece);
            if (type < 0 || type >= MoveTables.PIECE_VALUES.length) {
                log.warn("非法棋子类型: pos={}, piece={}, type={}", pos, piece, type);
                continue;
            }

            int row = BitBoard.row(pos);
            int col = BitBoard.col(pos);
            PieceColor pieceColor = BitBoard.getColor(piece);
            int pieceScore = MoveTables.PIECE_VALUES[type];
            pieceScore += getPieceSquareScore(type, pieceColor, row, col);
            pieceScore += getMobilityScore(board, pos, piece, row, col);

            if (type == PieceType.PAWN.ordinal() + 1) {
                pieceScore += getPawnStructureScore(board, pos, pieceColor, row, col);
                if (pieceColor == PieceColor.RED) {
                    redPawnCount++;
                } else {
                    blackPawnCount++;
                }
            }

            if (type == PieceType.ROOK.ordinal() + 1
                || type == PieceType.HORSE.ordinal() + 1
                || type == PieceType.CANNON.ordinal() + 1) {
                remainingMajorPieces++;
            }

            if (pieceColor == PieceColor.RED) {
                score += pieceScore;
            } else {
                score -= pieceScore;
            }
        }

        int endgameWeight = Math.max(0, 8 - remainingMajorPieces);
        score += getAdvancedPawnPressure(board, PieceColor.RED, redPawnCount, endgameWeight);
        score -= getAdvancedPawnPressure(board, PieceColor.BLACK, blackPawnCount, endgameWeight);
        score += getKingSafetyScore(board, PieceColor.RED, endgameWeight);
        score -= getKingSafetyScore(board, PieceColor.BLACK, endgameWeight);
        score += getThreatScore(board, PieceColor.RED);
        score -= getThreatScore(board, PieceColor.BLACK);
        
        if (currentDepth <= 1) {
            log.debug("评估原始分数={}, 视角={}", score, color);
        }
        
        return (color == PieceColor.RED) ? score : -score;
    }

    private int getPositionalMoveOrderingScore(BitBoard board, BitBoard.Move move, PieceColor color) {
        if (BitBoard.getType(move.piece) != PieceType.PAWN.ordinal() + 1) {
            return 0;
        }

        int fromRow = BitBoard.row(move.from);
        int fromCol = BitBoard.col(move.from);
        int toRow = BitBoard.row(move.to);
        int toCol = BitBoard.col(move.to);

        if (!isCrossedRiver(color, fromRow)) {
            return 0;
        }

        int score = 0;
        if (fromRow == toRow) {
            score += 12;
            score += FILE_CONTROL_BONUS[toCol];
        }
        if (Math.abs(toCol - 4) < Math.abs(fromCol - 4)) {
            score += 8;
        }
        score += Math.max(0, getPieceSquareScore(PieceType.PAWN.ordinal() + 1, color, toRow, toCol)
            - getPieceSquareScore(PieceType.PAWN.ordinal() + 1, color, fromRow, fromCol)) / 2;
        return score;
    }

    private int getPieceSquareScore(int pieceType, PieceColor color, int row, int col) {
        int tableRow = color == PieceColor.RED ? row : mirrorRow(row);
        return switch (pieceType) {
            case 1 -> KING_PST[tableRow][col];
            case 4 -> HORSE_PST[tableRow][col];
            case 5 -> ROOK_PST[tableRow][col];
            case 6 -> CANNON_PST[tableRow][col];
            case 7 -> PAWN_PST[tableRow][col];
            default -> 0;
        };
    }

    private int getPawnStructureScore(BitBoard board, int pos, PieceColor color, int row, int col) {
        int score = FILE_CONTROL_BONUS[col];
        score += color == PieceColor.RED ? ADVANCE_BONUS_RED[row] : ADVANCE_BONUS_BLACK[row];

        if (isCrossedRiver(color, row)) {
            score += 18;

            int lateralFreedom = 0;
            if (board.getPiece(pos - 1) == MoveTables.EMPTY) {
                lateralFreedom++;
            }
            if (board.getPiece(pos + 1) == MoveTables.EMPTY) {
                lateralFreedom++;
            }
            score += lateralFreedom * 6;
        }

        if (isFriendlyPawn(board.getPiece(pos - 1), color) || isFriendlyPawn(board.getPiece(pos + 1), color)) {
            score += 10;
        }

        return score;
    }

    private int getMobilityScore(BitBoard board, int pos, byte piece, int row, int col) {
        int type = BitBoard.getType(piece);
        return switch (type) {
            case 4 -> getHorseMobility(board, pos) * 3;
            case 5 -> getSlidingMobility(board, pos, new int[]{-16, 16, -1, 1});
            case 6 -> getCannonMobility(board, pos);
            case 1 -> getKingMobility(pos) * 2;
            default -> 0;
        };
    }

    private int getHorseMobility(BitBoard board, int pos) {
        short[][] moves = MoveTables.HORSE_MOVES[pos];
        if (moves == null) {
            return 0;
        }

        int mobility = 0;
        for (short[] move : moves) {
            if (move == null || move.length < 2) {
                continue;
            }
            if (board.getPiece(move[1]) == MoveTables.EMPTY) {
                byte targetPiece = board.getPiece(move[0]);
                if (targetPiece == MoveTables.EMPTY || BitBoard.isRed(targetPiece) != BitBoard.isRed(board.getPiece(pos))) {
                    mobility++;
                }
            }
        }
        return mobility;
    }

    private int getSlidingMobility(BitBoard board, int pos, int[] deltas) {
        int mobility = 0;
        boolean isRed = BitBoard.isRed(board.getPiece(pos));
        for (int delta : deltas) {
            int current = pos;
            while (true) {
                current += delta;
                byte target = board.getPiece(current);
                if (target == MoveTables.SENTINEL) {
                    break;
                }
                if (target == MoveTables.EMPTY) {
                    mobility++;
                    continue;
                }
                if (BitBoard.isRed(target) != isRed) {
                    mobility++;
                }
                break;
            }
        }
        return mobility;
    }

    private int getCannonMobility(BitBoard board, int pos) {
        int mobility = 0;
        boolean isRed = BitBoard.isRed(board.getPiece(pos));
        int[] deltas = {-16, 16, -1, 1};
        for (int delta : deltas) {
            int current = pos;
            boolean hasScreen = false;
            while (true) {
                current += delta;
                byte target = board.getPiece(current);
                if (target == MoveTables.SENTINEL) {
                    break;
                }
                if (!hasScreen) {
                    if (target == MoveTables.EMPTY) {
                        mobility++;
                    } else {
                        hasScreen = true;
                    }
                } else if (target != MoveTables.EMPTY) {
                    if (BitBoard.isRed(target) != isRed) {
                        mobility++;
                    }
                    break;
                }
            }
        }
        return mobility;
    }

    private int getKingMobility(int pos) {
        short[] kingMoves = MoveTables.KING_MOVES[pos];
        if (kingMoves == null) {
            return 0;
        }

        int mobility = 0;
        for (short target : kingMoves) {
            if (target != 0) {
                mobility++;
            }
        }
        return mobility;
    }

    private int getThreatScore(BitBoard board, PieceColor color) {
        int score = 0;

        for (int pos = MoveTables.VALID_START; pos <= MoveTables.VALID_END; pos++) {
            byte piece = board.getPiece(pos);
            if (piece == MoveTables.EMPTY || piece == MoveTables.SENTINEL || BitBoard.getColor(piece) != color) {
                continue;
            }

            int pieceType = BitBoard.getType(piece);
            if (pieceType == PieceType.KING.ordinal() + 1) {
                continue;
            }

            int pieceValue = THREAT_VALUE[pieceType];
            if (pieceValue <= 0) {
                continue;
            }

            int attackers = countAttackers(board, pos, oppositeColor(color));
            if (attackers == 0) {
                continue;
            }

            int defenders = countAttackers(board, pos, color);
            int lightestAttacker = getLeastValuableAttacker(board, pos, oppositeColor(color));

            if (defenders == 0) {
                score -= pieceValue / 2;
                if (lightestAttacker > 0 && lightestAttacker < pieceValue) {
                    score -= (pieceValue - lightestAttacker) / 2;
                }
                continue;
            }

            if (lightestAttacker > 0 && lightestAttacker < pieceValue) {
                score -= Math.max(6, (pieceValue - lightestAttacker) / 3);
            }
            if (attackers > defenders) {
                score -= Math.max(4, pieceValue / 5);
            }
        }

        return score;
    }

    private int countAttackers(BitBoard board, int targetPos, PieceColor attackerColor) {
        int attackers = 0;

        for (int pos = MoveTables.VALID_START; pos <= MoveTables.VALID_END; pos++) {
            byte piece = board.getPiece(pos);
            if (piece == MoveTables.EMPTY || piece == MoveTables.SENTINEL || BitBoard.getColor(piece) != attackerColor) {
                continue;
            }
            if (canAttackSquare(board, pos, targetPos, piece)) {
                attackers++;
            }
        }

        return attackers;
    }

    private int getLeastValuableAttacker(BitBoard board, int targetPos, PieceColor attackerColor) {
        int leastValue = Integer.MAX_VALUE;

        for (int pos = MoveTables.VALID_START; pos <= MoveTables.VALID_END; pos++) {
            byte piece = board.getPiece(pos);
            if (piece == MoveTables.EMPTY || piece == MoveTables.SENTINEL || BitBoard.getColor(piece) != attackerColor) {
                continue;
            }
            if (!canAttackSquare(board, pos, targetPos, piece)) {
                continue;
            }

            leastValue = Math.min(leastValue, THREAT_VALUE[BitBoard.getType(piece)]);
        }

        return leastValue == Integer.MAX_VALUE ? 0 : leastValue;
    }

    private boolean canAttackSquare(BitBoard board, int from, int to, byte piece) {
        return switch (BitBoard.getType(piece)) {
            case 1 -> canKingAttack(board, from, to);
            case 4 -> canHorseAttack(board, from, to);
            case 5 -> canRookAttack(board, from, to);
            case 6 -> canCannonAttack(board, from, to);
            case 7 -> canPawnAttack(from, to, BitBoard.getColor(piece));
            default -> false;
        };
    }

    private boolean canKingAttack(BitBoard board, int from, int to) {
        if (BitBoard.col(from) == BitBoard.col(to)) {
            int min = Math.min(from, to);
            int max = Math.max(from, to);
            for (int pos = min + 16; pos < max; pos += 16) {
                if (board.getPiece(pos) != MoveTables.EMPTY) {
                    return false;
                }
            }
            return true;
        }

        short[] kingMoves = MoveTables.KING_MOVES[from];
        if (kingMoves == null) {
            return false;
        }
        for (short target : kingMoves) {
            if (target == to) {
                return true;
            }
        }
        return false;
    }

    private boolean canHorseAttack(BitBoard board, int from, int to) {
        short[][] moves = MoveTables.HORSE_MOVES[from];
        if (moves == null) {
            return false;
        }
        for (short[] move : moves) {
            if (move != null && move.length >= 2 && move[0] == to) {
                return board.getPiece(move[1]) == MoveTables.EMPTY;
            }
        }
        return false;
    }

    private boolean canRookAttack(BitBoard board, int from, int to) {
        if (BitBoard.row(from) != BitBoard.row(to) && BitBoard.col(from) != BitBoard.col(to)) {
            return false;
        }

        int delta = BitBoard.row(from) == BitBoard.row(to)
            ? (to > from ? 1 : -1)
            : (to > from ? 16 : -16);

        for (int pos = from + delta; pos != to; pos += delta) {
            if (board.getPiece(pos) != MoveTables.EMPTY) {
                return false;
            }
        }
        return true;
    }

    private boolean canCannonAttack(BitBoard board, int from, int to) {
        if (BitBoard.row(from) != BitBoard.row(to) && BitBoard.col(from) != BitBoard.col(to)) {
            return false;
        }

        int delta = BitBoard.row(from) == BitBoard.row(to)
            ? (to > from ? 1 : -1)
            : (to > from ? 16 : -16);
        int blockers = 0;

        for (int pos = from + delta; pos != to; pos += delta) {
            if (board.getPiece(pos) != MoveTables.EMPTY) {
                blockers++;
                if (blockers > 1) {
                    return false;
                }
            }
        }
        return blockers == 1;
    }

    private boolean canPawnAttack(int from, int to, PieceColor color) {
        short[][] moves = MoveTables.PAWN_MOVES[from];
        if (moves == null || moves.length < 2) {
            return false;
        }

        short[] targets = color == PieceColor.RED ? moves[0] : moves[1];
        if (targets == null) {
            return false;
        }
        for (short target : targets) {
            if (target == to) {
                return true;
            }
        }
        return false;
    }

    private int getAdvancedPawnPressure(BitBoard board, PieceColor color, int pawnCount, int endgameWeight) {
        if (pawnCount == 0) {
            return 0;
        }

        int pressure = 0;
        int enemyKingPos = board.getKingPos(oppositeColor(color));
        int enemyKingCol = BitBoard.col(enemyKingPos);
        int enemyKingRow = BitBoard.row(enemyKingPos);

        for (int pos = MoveTables.VALID_START; pos <= MoveTables.VALID_END; pos++) {
            byte piece = board.getPiece(pos);
            if (!isFriendlyPawn(piece, color)) {
                continue;
            }

            int row = BitBoard.row(pos);
            int col = BitBoard.col(pos);
            if (isCrossedRiver(color, row)) {
                pressure += 6 + endgameWeight;
            }
            if (Math.abs(col - enemyKingCol) <= 1) {
                pressure += 4 + endgameWeight;
            }
            if (Math.abs(row - enemyKingRow) <= 2) {
                pressure += 3 + endgameWeight;
            }
        }

        return pressure;
    }

    private int getKingSafetyScore(BitBoard board, PieceColor color, int endgameWeight) {
        int kingPos = board.getKingPos(color);
        int row = BitBoard.row(kingPos);
        int col = BitBoard.col(kingPos);
        int score = 24;

        int guards = 0;
        for (int delta : new int[]{-16, 16, -1, 1, -17, -15, 15, 17}) {
            byte neighbor = board.getPiece(kingPos + delta);
            if (neighbor == MoveTables.SENTINEL || neighbor == MoveTables.EMPTY) {
                continue;
            }
            if (BitBoard.getColor(neighbor) == color) {
                guards++;
            }
        }
        score += guards * 6;

        if (board.isInCheck(color)) {
            score -= 40;
        }
        if (board.isAttacked(kingPos + 1, color) && col < 5) {
            score -= 8;
        }
        if (board.isAttacked(kingPos - 1, color) && col > 3) {
            score -= 8;
        }
        if (board.isAttacked(kingPos + (color == PieceColor.RED ? 16 : -16), color)) {
            score -= 10;
        }

        if (color == PieceColor.RED && row > 1) {
            score -= (row - 1) * Math.max(1, endgameWeight);
        }
        if (color == PieceColor.BLACK && row < 8) {
            score -= (8 - row) * Math.max(1, endgameWeight);
        }

        return score;
    }

    private boolean isCrossedRiver(PieceColor color, int row) {
        return color == PieceColor.RED ? row >= 5 : row <= 4;
    }

    private int mirrorRow(int row) {
        return 9 - row;
    }

    private boolean isFriendlyPawn(byte piece, PieceColor color) {
        return piece != MoveTables.EMPTY
            && piece != MoveTables.SENTINEL
            && BitBoard.getType(piece) == PieceType.PAWN.ordinal() + 1
            && BitBoard.getColor(piece) == color;
    }
    
    /**
     * 获取主变线（Principal Variation）
     */
    private String getPVLine(BitBoard board, int depth) {
        StringBuilder sb = new StringBuilder();
        BitBoard boardCopy = board.copy();
        Set<Long> visitedHashes = new HashSet<>();
        
        for (int i = 0; i < depth && i < 10; i++) {
            long hash = boardCopy.getZobristHash();
            if (!visitedHashes.add(hash)) {
                break;
            }

            TranspositionTable.TTEntry entry = transpositionTable.probe(hash, 0);
            
            if (entry == null || entry.bestMove == 0) break;
            
            int from = entry.bestMove >> 8;
            int to = entry.bestMove & 0xFF;

            PieceColor sideToMove = (i % 2 == 0) ? PieceColor.RED : PieceColor.BLACK;
            List<BitBoard.Move> legalMoves = generateLegalMoves(boardCopy, sideToMove, false);

            BitBoard.Move pvMove = null;
            for (BitBoard.Move move : legalMoves) {
                if (move.from == from && move.to == to) {
                    pvMove = move;
                    break;
                }
            }

            if (pvMove == null) {
                break;
            }

            if (sb.length() > 0) {
                sb.append(' ');
            }
            
            sb.append(String.format("(%d,%d)->(%d,%d)", 
                BitBoard.row(from), BitBoard.col(from),
                BitBoard.row(to), BitBoard.col(to)));
            
            boardCopy.makeMove(pvMove);
        }
        
        return sb.toString();
    }
    
    /**
     * 编码走法（from * 256 + to）
     */
    private int encodeMove(int from, int to) {
        return (from << 8) | to;
    }
    
    /**
     * 检查是否超时
     */
    private boolean isTimeUp() {
        return System.currentTimeMillis() - startTime >= timeLimit;
    }
    
    /**
     * 获取对方颜色
     */
    private PieceColor oppositeColor(PieceColor color) {
        return (color == PieceColor.RED) ? PieceColor.BLACK : PieceColor.RED;
    }

    /**
     * 依据真实对局历史过滤 AI 根节点的长将/长捉禁着。
     */
    private boolean isForbiddenRepetitionMove(BitBoard boardAfterMove, PieceColor mover) {
        if (positionHistory.isEmpty()) {
            return false;
        }

        PieceColor defender = oppositeColor(mover);
        long currentHash = boardAfterMove.getZobristHash();
        boolean givesCheck = boardAfterMove.isInCheck(defender);

        if (givesCheck) {
            return countRecentMatches(mover, currentHash, true, Collections.emptySet()) >= REPETITION_FORBIDDEN_THRESHOLD;
        }

        Set<Integer> chasedTargets = collectChasedTargets(boardAfterMove, mover);
        if (chasedTargets.isEmpty()) {
            return false;
        }

        return countRecentMatches(mover, currentHash, false, chasedTargets) >= REPETITION_FORBIDDEN_THRESHOLD;
    }

    private int countRecentMatches(PieceColor mover, long hash, boolean requireCheck, Set<Integer> chasedTargets) {
        int matches = 0;

        for (int i = positionHistory.size() - 1; i >= 0; i--) {
            PositionRecord record = positionHistory.get(i);
            if (record.mover != mover) {
                continue;
            }

            if (requireCheck) {
                if (!record.givesCheck) {
                    break;
                }
            } else {
                if (record.givesCheck || Collections.disjoint(record.chasedTargets, chasedTargets)) {
                    break;
                }
            }

            if (record.hash == hash) {
                matches++;
            }
        }

        return matches;
    }

    private Set<Integer> collectChasedTargets(BitBoard board, PieceColor attacker) {
        Set<Integer> chasedTargets = new HashSet<>();
        PieceColor defender = oppositeColor(attacker);

        for (int pos = MoveTables.VALID_START; pos <= MoveTables.VALID_END; pos++) {
            byte piece = board.getPiece(pos);
            if (piece == MoveTables.EMPTY || piece == MoveTables.SENTINEL) {
                continue;
            }
            if (BitBoard.getColor(piece) != defender) {
                continue;
            }

            int type = BitBoard.getType(piece);
            if (type == PieceType.KING.ordinal() + 1) {
                continue;
            }

            if (board.isAttacked(pos, defender)) {
                chasedTargets.add((pos << 4) | type);
            }
        }

        return chasedTargets;
    }

    private void rebuildPositionHistory(List<HistoryMove> historyMoves) {
        positionHistory.clear();
        if (historyMoves == null || historyMoves.isEmpty()) {
            return;
        }

        BitBoard replayBoard = new BitBoard();
        PieceColor mover = PieceColor.RED;

        for (HistoryMove historyMove : historyMoves) {
            byte piece = replayBoard.getPiece(historyMove.from);
            if (piece == MoveTables.EMPTY || piece == MoveTables.SENTINEL) {
                log.warn("跳过无法重放的历史走法: from={}, to={}", historyMove.from, historyMove.to);
                positionHistory.clear();
                return;
            }

            BitBoard.Move replayMove = new BitBoard.Move(historyMove.from, historyMove.to, piece);
            byte captured = replayBoard.makeMove(replayMove);
            replayMove.captured = captured;

            PieceColor defender = oppositeColor(mover);
            positionHistory.add(new PositionRecord(
                replayBoard.getZobristHash(),
                mover,
                replayBoard.isInCheck(defender),
                collectChasedTargets(replayBoard, mover)
            ));

            mover = defender;
        }
    }
    
    /**
     * 走法记录类
     */
    private static class Move {
        final int from;
        final int to;
        final int score;
        
        Move(int from, int to, int score) {
            this.from = from;
            this.to = to;
            this.score = score;
        }
    }
    
    public SearchConfig getConfig() {
        return config;
    }
    
    public void setConfig(SearchConfig config) {
        this.config = config;
    }
}
