package com.zhongkao.admission.domain.dto;

public record RunParams(int year, int lMin, int g1, int delta, int scoreMax) {

    public RunParams {
        if (lMin < 0 || g1 < lMin || delta <= 0 || scoreMax < g1) {
            throw new IllegalArgumentException("Required: 0 <= L <= G1 <= scoreMax and delta > 0");
        }

        long intervals = ((long) g1 - lMin + delta - 1) / delta;
        if (1 + intervals > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("The last gradient exceeds the integer range");
        }
    }
}
