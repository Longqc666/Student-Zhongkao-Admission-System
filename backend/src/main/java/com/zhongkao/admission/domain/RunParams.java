package com.zhongkao.admission.domain;

public record RunParams(int g1, int delta, int l, int maxScore) {
    public static final int DEFAULT_MAX_SCORE = 810;
    public static final int DEFAULT_DELTA = 40;

    public RunParams {
        if (delta <= 0) {
            throw new IllegalArgumentException("Δ 必须大于 0");
        }
        if (l < 0) {
            throw new IllegalArgumentException("L 不能为负数");
        }
        if (g1 < l) {
            throw new IllegalArgumentException("G1 不能低于 L");
        }
        if (maxScore < g1) {
            throw new IllegalArgumentException("maxScore 不能低于 G1");
        }
    }

    public static RunParams of(Integer g1, Integer delta, Integer l, Integer maxScore) {
        return new RunParams(
                g1 == null ? 720 : g1,
                delta == null ? DEFAULT_DELTA : delta,
                l == null ? 600 : l,
                maxScore == null ? DEFAULT_MAX_SCORE : maxScore
        );
    }
}
