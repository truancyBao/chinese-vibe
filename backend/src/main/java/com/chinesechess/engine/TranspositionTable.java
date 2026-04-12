package com.chinesechess.engine;

import org.springframework.stereotype.Component;
import com.chinesechess.engine.config.SearchConfig;

/**
 * 置换表（Transposition Table）
 * 用于缓存已搜索过的局面，避免重复计算
 * 
 * 条目格式：
 * - hash: 完整64位哈希（验证碰撞）
 * - depth: 搜索深度
 * * - flag: 分数类型（EXACT精确值/LOWER下界/UPPER上界）
 * - score: 评估分数
 * - bestMove: 最佳走法（用于走法排序）
 * - age: 世代（用于替换策略）
 */
@Component
public class TranspositionTable {
    private static final int DEFAULT_TABLE_SIZE = 1_000_000;
    
    // 分数类型常量
    public static final byte EXACT = 0;
    public static final byte LOWER = 1;  // 下界（至少这么好）
    public static final byte UPPER = 2;  // 上界（至多这么差）
    
    // 置换表条目
    public static class TTEntry {
        public long hash;      // 完整哈希值
        public byte depth;     // 搜索深度
        public byte flag;      // 分数类型
        public int score;      // 评估分数
        public int bestMove;   // 最佳走法（一维：from * 256 + to）
        public short age;      // 世代

        public TTEntry() {}

        public TTEntry(long hash, byte depth, byte flag, int score, int bestMove, short age) {
            this.hash = hash;
            this.depth = depth;
            this.flag = flag;
            this.score = score;
            this.bestMove = bestMove;
            this.age = age;
        }
    }
    
    private TTEntry[] table;
    private int size;
    private short currentAge = 0;
    private long probeCount = 0;
    private long hitCount = 0;
    private long storeCount = 0;
    
    public TranspositionTable(SearchConfig config) {
        this.size = config.getTranspositionTableSize() > 0 ? config.getTranspositionTableSize() : DEFAULT_TABLE_SIZE;
        this.table = new TTEntry[size];
        
        // 预创建条目对象（避免搜索时频繁GC）
        for (int i = 0; i < size; i++) {
            table[i] = new TTEntry();
        }
    }
    
    /**
     * 查询置换表
     * @param hash 当前局面哈希
     * @param depth 当前搜索深度
     * @return 匹配的条目，如果没有则返回null
     */
    public TTEntry probe(long hash, int depth) {
        if (!enabled) return null;
        
        probeCount++;
        int index = getIndex(hash);
        TTEntry entry = table[index];
        
        // 验证哈希匹配且深度足够
        if (entry.hash == hash && entry.depth >= depth) {
            hitCount++;
            return entry;
        }
        
        return null;
    }
    
    /**
     * 存储到置换表
     * @param hash 局面哈希
     * @param depth 搜索深度
     * @param flag 分数类型
     * @param score 评估分数
     * @param bestMove 最佳走法
     */
    public void store(long hash, int depth, byte flag, int score, int bestMove) {
        if (!enabled) return;
        
        int index = getIndex(hash);
        TTEntry existing = table[index];
        
        boolean shouldReplace = shouldReplace(existing, hash, depth, flag);
        
        if (shouldReplace) {
            existing.hash = hash;
            existing.depth = (byte) depth;
            existing.flag = flag;
            existing.score = score;
            existing.bestMove = bestMove;
            existing.age = currentAge;
            storeCount++;
        }
    }

    public void newSearch() {
        currentAge++;
        if (currentAge < 0) {
            currentAge = 0;
            for (TTEntry entry : table) {
                entry.hash = 0;
                entry.depth = 0;
                entry.flag = 0;
                entry.score = 0;
                entry.bestMove = 0;
                entry.age = 0;
            }
        }
    }
    
    /**
     * 清空置换表
     */
    public void clear() {
        currentAge = 0;
        for (TTEntry entry : table) {
            entry.hash = 0;
            entry.depth = 0;
            entry.flag = 0;
            entry.score = 0;
            entry.bestMove = 0;
            entry.age = 0;
        }
    }

    private int getIndex(long hash) {
        int mixed = (int) (hash ^ (hash >>> 32));
        return Math.floorMod(mixed, size);
    }

    private boolean shouldReplace(TTEntry existing, long hash, int depth, byte flag) {
        if (existing.hash == 0) {
            return true;
        }

        if (existing.hash == hash) {
            if (depth > existing.depth) {
                return true;
            }
            if (depth == existing.depth && flagPriority(flag) >= flagPriority(existing.flag)) {
                return true;
            }
            return false;
        }

        if (Short.compareUnsigned(existing.age, currentAge) != 0) {
            return true;
        }

        if (depth > existing.depth) {
            return true;
        }

        if (depth == existing.depth && flagPriority(flag) > flagPriority(existing.flag)) {
            return true;
        }

        return false;
    }

    private int flagPriority(byte flag) {
        if (flag == EXACT) {
            return 3;
        }
        if (flag == LOWER) {
            return 2;
        }
        return 1;
    }
    
    /**
     * 获取统计信息
     */
    public Stats getStats() {
        return new Stats(probeCount, hitCount, storeCount);
    }
    
    /**
     * 重置统计
     */
    public void resetStats() {
        probeCount = 0;
        hitCount = 0;
        storeCount = 0;
    }
    
    public static class Stats {
        public final long probes;
        public final long hits;
        public final long stores;
        
        public Stats(long probes, long hits, long stores) {
            this.probes = probes;
            this.hits = hits;
            this.stores = stores;
        }
        
        public double getHitRate() {
            return probes > 0 ? (double) hits / probes * 100 : 0;
        }
        
        @Override
        public String toString() {
            return String.format("TT Stats: probes=%d, hits=%d (%.1f%%), stores=%d",
                probes, hits, getHitRate(), stores);
        }
    }
    
    // 开关控制
    private boolean enabled = true;
    
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
    
    public boolean isEnabled() {
        return enabled;
    }
}
