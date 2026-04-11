package com.chinesechess.engine;

import org.springframework.stereotype.Component;
import com.chinesechess.engine.config.SearchConfig;
import com.chinesechess.model.PieceColor;

/**
 * 历史启发（History Heuristic）
 * 
 * 原理：在搜索中引起beta截断的走法往往是好走法，
 * 给这些走法增加历史分数，后续搜索优先尝试。
 * 
 * 历史表结构：[颜色][起始位置][目标位置] = 分数
 * 使用深度平方加权，定期衰减防止溢出。
 */
@Component
public class HistoryHeuristic {
    
    // 历史表大小：2种颜色 * 256位置 * 256位置
    private static final int TABLE_SIZE = 2 * 256 * 256;
    
    // 使用int数组，理论上最大深度20，分数上限约 400 * 400 = 160000
    // 使用 long 防止溢出，虽然实际上很难达到
    private final long[] historyTable;
    
    private boolean enabled = true;
    
    public HistoryHeuristic(SearchConfig config) {
        this.historyTable = new long[TABLE_SIZE];
        this.enabled = config.isEnableHistoryHeuristic();
    }
    
    /**
     * 更新历史分数（发生beta截断时调用）
     * @param color 当前方颜色
     * @param from 起始位置（一维索引）
     * @param to 目标位置（一维索引）
     * @param depth 剩余搜索深度
     */
    public void update(PieceColor color, int from, int to, int depth) {
        if (!enabled) return;
        
        int index = getIndex(color, from, to);
        // 深度平方加权：更深的搜索结果更可靠
        historyTable[index] += (long) depth * depth;
    }
    
    /**
     * 获取历史分数（用于走法排序）
     * @param color 当前方颜色
     * @param from 起始位置
     * @param to 目标位置
     * @return 历史分数
     */
    public long getScore(PieceColor color, int from, int to) {
        if (!enabled) return 0;
        
        int index = getIndex(color, from, to);
        return historyTable[index];
    }
    
    /**
     * 衰减历史表（定期调用，防止溢出并适应局面变化）
     * 通常每完成一次搜索后调用
     */
    public void decay() {
        if (!enabled) return;
        
        for (int i = 0; i < TABLE_SIZE; i++) {
            historyTable[i] = historyTable[i] >> 1;  // 除以2
        }
    }
    
    /**
     * 清空历史表
     */
    public void clear() {
        for (int i = 0; i < TABLE_SIZE; i++) {
            historyTable[i] = 0;
        }
    }
    
    /**
     * 计算数组索引
     */
    private int getIndex(PieceColor color, int from, int to) {
        // 颜色：0=红，1=黑
        int colorIndex = (color == PieceColor.RED) ? 0 : 1;
        return (colorIndex << 16) | (from << 8) | to;
    }
    
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
    
    public boolean isEnabled() {
        return enabled;
    }
    
    /**
     * 获取当前最大分数（用于归一化）
     */
    public long getMaxScore() {
        long max = 0;
        for (long score : historyTable) {
            if (score > max) max = score;
        }
        return max;
    }
}
