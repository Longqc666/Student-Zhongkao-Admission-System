package com.zhongkao.admission.domain.sort;

import com.zhongkao.admission.domain.dto.RunParams;

import java.util.Objects;

public final class GradientLine {

    public static final int INELIGIBLE = 0;
    public static final int TOP = 1;

    private final RunParams params;

    public GradientLine(RunParams params) {
        this.params = Objects.requireNonNull(params, "params");
    }

    public int bucketOf(int score) {
        if (score < params.lMin()) {
            return INELIGIBLE;
        }
        if (score >= params.g1()) {
            return TOP;
        }

        // At an exact boundary, keep the score in the higher gradient.
        int distance = params.g1() - score;
        return 2 + (distance - 1) / params.delta();
    }

    public boolean eligible(int score) {
        return bucketOf(score) != INELIGIBLE;
    }

    public int lastBucket() {
        return bucketOf(params.lMin());
    }
}
