package com.chinesechess.engine.config;

/**
 * 搜索档案：按难度选择不同的搜索行为，而不只是调整思考时间。
 */
public record SearchProfile(
    String name,
    double timeBudgetRatio,
    int rootFullWindowMoves,
    boolean enableRootMoveStabilityStop
) {

    public static SearchProfile forDifficulty(int difficultySeconds) {
        if (difficultySeconds <= 5) {
            return new SearchProfile("FAST_SAFE", 0.88, 3, true);
        }

        if (difficultySeconds <= 10) {
            return new SearchProfile("STANDARD", 0.92, 1, false);
        }

        if (difficultySeconds <= 30) {
            return new SearchProfile("DEEP", 0.95, 1, false);
        }

        return new SearchProfile("TOURNAMENT", 0.97, 1, false);
    }
}
