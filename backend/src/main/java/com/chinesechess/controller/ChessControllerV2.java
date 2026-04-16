package com.chinesechess.controller;

import com.chinesechess.engine.BitBoard;
import com.chinesechess.engine.SearchEngine;
import com.chinesechess.engine.config.SearchProfile;
import com.chinesechess.model.PieceColor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;

/**
 * 象棋AI控制器（新版）
 * 支持一维数组棋盘传输
 */
@Slf4j
@RestController
@RequestMapping("/api/chess")
@RequiredArgsConstructor
public class ChessControllerV2 {
    
    private final SearchEngine searchEngine;
    
    /**
     * AI计算最佳走法
     * @param request 包含board（一维数组256元素）和aiColor
     * @return AI走法
     */
    @PostMapping("/ai-move")
    public ResponseEntity<Map<String, Object>> getAiMove(@RequestBody Map<String, Object> request) {
        long startTime = System.currentTimeMillis();
        
        try {
            log.info("收到AI移动请求: {}", request);
            
            // 解析AI颜色
            String aiColorStr = (String) request.get("aiColor");
            log.info("解析AI颜色: raw={}, upper={}", aiColorStr, aiColorStr != null ? aiColorStr.toUpperCase() : "null");
            PieceColor aiColor = PieceColor.valueOf(aiColorStr.toUpperCase());
            log.info("AI颜色解析结果: {}", aiColor);
            
            // 解析难度（秒数）
            Integer difficulty = (Integer) request.get("difficulty");
            int difficultySeconds = difficulty != null ? difficulty : 5;
            long timeLimit = difficultySeconds * 1000L;
            SearchProfile searchProfile = SearchProfile.forDifficulty(difficultySeconds);
            
            // 解析一维棋盘
            @SuppressWarnings("unchecked")
            List<Integer> boardArray = (List<Integer>) request.get("board");
            BitBoard board = parseBoard(boardArray);

            @SuppressWarnings("unchecked")
            List<Map<String, Object>> moveHistory = (List<Map<String, Object>>) request.get("moveHistory");
            List<SearchEngine.HistoryMove> historyMoves = parseMoveHistory(moveHistory);
            
            // 执行搜索
            SearchEngine.SearchResult result = searchEngine.search(board, aiColor, timeLimit, searchProfile, historyMoves);
            
            Map<String, Object> response = new HashMap<>();
            if (result != null) {
                response.put("success", true);
                response.put("move", Map.of(
                    "from", result.from,
                    "to", result.to,
                    "fromRow", BitBoard.row(result.from),
                    "fromCol", BitBoard.col(result.from),
                    "toRow", BitBoard.row(result.to),
                    "toCol", BitBoard.col(result.to)
                ));
                response.put("score", result.score);
                response.put("depth", result.depth);
                response.put("nodes", result.nodes);
                response.put("timeMs", result.timeMs);
                response.put("pvLine", result.pvLine);
                
                log.info("AI搜索完成: 深度={}, 节点={}, 用时={}ms", 
                    result.depth, result.nodes, result.timeMs);
            } else {
                response.put("success", false);
                boolean inCheck = board.isInCheck(aiColor);
                response.put("message", inCheck ? "AI被绝杀" : "AI被困毙");
                response.put("endgame", true);
                response.put("endgameType", inCheck ? "checkmate" : "stalemate");
                response.put("winner", aiColor == PieceColor.RED ? PieceColor.BLACK.name().toLowerCase() : PieceColor.RED.name().toLowerCase());
            }
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("AI移动计算失败", e);
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("success", false);
            errorResponse.put("message", "AI计算失败: " + e.getMessage());
            return ResponseEntity.internalServerError().body(errorResponse);
        }
    }
    
    /**
     * 获取AI引擎状态
     */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getStatus() {
        Map<String, Object> response = new HashMap<>();
        response.put("status", "ok");
        response.put("version", "2.0");
        response.put("features", Map.of(
            "transpositionTable", searchEngine.getConfig().isEnableTranspositionTable(),
            "historyHeuristic", searchEngine.getConfig().isEnableHistoryHeuristic(),
            "quiescenceSearch", searchEngine.getConfig().isEnableQuiescenceSearch(),
            "iterativeDeepening", searchEngine.getConfig().isEnableIterativeDeepening()
        ));
        return ResponseEntity.ok(response);
    }
    
    /**
     * 解析一维棋盘
     * @param boardArray 256元素整数数组（前端格式：行0是顶部/黑方，行9是底部/红方）
     * @return BitBoard对象（后端格式：行0是底部/红方，行9是顶部/黑方）
     */
    private BitBoard parseBoard(List<Integer> boardArray) {
        if (boardArray == null || boardArray.size() != 256) {
            throw new IllegalArgumentException("棋盘数据必须是256个整数");
        }
        
        // 创建空棋盘（不调用initializeBoard以免污染状态）
        BitBoard board = new BitBoard(true);
        
        // 解析棋盘并进行坐标转换
        // 前端: 行0=顶部(黑方), 行9=底部(红方)
        // 后端: 行0=底部(红方), 行9=顶部(黑方)
        for (int i = 0; i < 256; i++) {
            int value = boardArray.get(i);
            
            if (value != 0) {
                // 将前端一维索引转换为行列
                int frontendRow = i >> 4;      // 0-15
                int frontendCol = i & 0x0F;    // 0-15
                
                // 只处理有效棋盘区域（列0-8，行0-9）
                if (frontendCol >= 0 && frontendCol <= 8 && frontendRow >= 0 && frontendRow <= 9) {
                    // 行坐标翻转：前端行0(顶部/黑方) -> 后端行9(顶部/黑方)
                    int backendRow = 9 - frontendRow;
                    int backendCol = frontendCol;  // 列0-8
                    
                    // 计算后端一维索引
                    // row+1: 1-10, col+1: 1-9
                    int backendPos = (backendRow + 1) * 16 + (backendCol + 1);
                    board.setPiece(backendPos, (byte) value);
                }
            }
        }
        
        // 重新计算Zobrist哈希和王的位置
        board.recomputeState();
        
        return board;
    }

    /**
     * 解析前端走子历史并转换为后端坐标。
     */
    private List<SearchEngine.HistoryMove> parseMoveHistory(List<Map<String, Object>> moveHistory) {
        List<SearchEngine.HistoryMove> result = new ArrayList<>();
        if (moveHistory == null) {
            return result;
        }

        for (Map<String, Object> move : moveHistory) {
            int fromRow = toInt(move.get("fromRow"));
            int fromCol = toInt(move.get("fromCol"));
            int toRow = toInt(move.get("toRow"));
            int toCol = toInt(move.get("toCol"));

            result.add(new SearchEngine.HistoryMove(
                BitBoard.pos(9 - fromRow, fromCol),
                BitBoard.pos(9 - toRow, toCol)
            ));
        }

        return result;
    }

    private int toInt(Object value) {
        if (value instanceof Number number) {
            return number.intValue();
        }
        throw new IllegalArgumentException("走子历史坐标格式错误: " + value);
    }
}
