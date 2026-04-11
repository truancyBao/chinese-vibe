package com.chinesechess.engine.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import lombok.Data;

/**
 * AI搜索引擎配置
 * 可通过application.yml配置各项优化开关
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "chess.ai")
public class SearchConfig {
    
    /** 是否启用置换表 */
    private boolean enableTranspositionTable = true;
    
    /** 是否启用历史启发 */
    private boolean enableHistoryHeuristic = true;
    
    /** 置换表大小（条目数） */
    private int transpositionTableSize = 1_000_000;
    
    /** 是否启用迭代加深 */
    private boolean enableIterativeDeepening = true;
    
    /** 是否启用静态搜索（静止期搜索） */
    private boolean enableQuiescenceSearch = true;
    
    /** 是否启用吃子优先排序 */
    private boolean enableMvvLva = true;
    
    /** 最大搜索深度（迭代加深上限） */
    private int maxDepth = 20;
    
    /** 是否启用杀手启发（Killer Heuristic） */
    private boolean enableKillerHeuristic = false;
    
    /** 是否启用空着剪枝（Null Move Pruning） */
    private boolean enableNullMovePruning = false;
    
    public boolean isEnableTranspositionTable() {
        return enableTranspositionTable;
    }
    
    public void setEnableTranspositionTable(boolean enableTranspositionTable) {
        this.enableTranspositionTable = enableTranspositionTable;
    }
    
    public boolean isEnableHistoryHeuristic() {
        return enableHistoryHeuristic;
    }
    
    public void setEnableHistoryHeuristic(boolean enableHistoryHeuristic) {
        this.enableHistoryHeuristic = enableHistoryHeuristic;
    }
    
    public int getTranspositionTableSize() {
        return transpositionTableSize;
    }
    
    public void setTranspositionTableSize(int transpositionTableSize) {
        this.transpositionTableSize = transpositionTableSize;
    }
    
    public boolean isEnableIterativeDeepening() {
        return enableIterativeDeepening;
    }
    
    public void setEnableIterativeDeepening(boolean enableIterativeDeepening) {
        this.enableIterativeDeepening = enableIterativeDeepening;
    }
    
    public boolean isEnableQuiescenceSearch() {
        return enableQuiescenceSearch;
    }
    
    public void setEnableQuiescenceSearch(boolean enableQuiescenceSearch) {
        this.enableQuiescenceSearch = enableQuiescenceSearch;
    }
    
    public boolean isEnableMvvLva() {
        return enableMvvLva;
    }
    
    public void setEnableMvvLva(boolean enableMvvLva) {
        this.enableMvvLva = enableMvvLva;
    }
    
    public int getMaxDepth() {
        return maxDepth;
    }
    
    public void setMaxDepth(int maxDepth) {
        this.maxDepth = maxDepth;
    }
    
    public boolean isEnableKillerHeuristic() {
        return enableKillerHeuristic;
    }
    
    public void setEnableKillerHeuristic(boolean enableKillerHeuristic) {
        this.enableKillerHeuristic = enableKillerHeuristic;
    }
    
    public boolean isEnableNullMovePruning() {
        return enableNullMovePruning;
    }
    
    public void setEnableNullMovePruning(boolean enableNullMovePruning) {
        this.enableNullMovePruning = enableNullMovePruning;
    }
}
