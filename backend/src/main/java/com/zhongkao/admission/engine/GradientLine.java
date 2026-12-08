package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.RunParams;

public final class GradientLine {
    private GradientLine() {
    }

    public static int bucket(int score, RunParams params) {
        if (score < params.l()) {
            return 0;
        }
        if (score >= params.g1()) {
            return 1;
        }
        return 2 + Math.floorDiv(params.g1() - score - 1, params.delta());
    }

    public static int maxBucket(RunParams params) {
        if (params.g1() <= params.l()) {
            return 1;
        }
        return 2 + Math.floorDiv(params.g1() - params.l() - 1, params.delta());
    }

    public static int lowerBound(int bucket, RunParams params) {
        if (bucket <= 0) {
            return Integer.MIN_VALUE;
        }
        if (bucket == 1) {
            return params.g1();
        }
        return params.g1() - (bucket - 1) * params.delta();
    }
}
