package com.zhongkao.admission.domain.sort;

import com.zhongkao.admission.domain.dto.PlanRef;
import com.zhongkao.admission.domain.dto.RunParams;

public enum BatchPolicy {

    FIRST(1, 1, false, true, false),
    SECOND(2, 3, true, true, true),
    THIRD(3, 6, false, false, true),
    FOURTH(4, 6, false, false, true);

    private final int batch;
    private final int maxWish;
    private final boolean isolatedByJunior;
    private final boolean requiresControlLine;
    private final boolean usesGradient;

    BatchPolicy(int batch, int maxWish, boolean isolatedByJunior,
                boolean requiresControlLine, boolean usesGradient) {
        this.batch = batch;
        this.maxWish = maxWish;
        this.isolatedByJunior = isolatedByJunior;
        this.requiresControlLine = requiresControlLine;
        this.usesGradient = usesGradient;
    }

    public int batch() {
        return batch;
    }

    public int maxWish() {
        return maxWish;
    }

    public boolean isolatedByJunior() {
        return isolatedByJunior;
    }

    public boolean requiresControlLine() {
        return requiresControlLine;
    }

    public boolean usesGradient() {
        return usesGradient;
    }

    public int threshold(RunParams params, PlanRef plan) {
        if (!requiresControlLine) {
            return params.lMin();
        }
        Integer line = plan.controlLine();
        if (line == null) {
            throw new IllegalArgumentException("A control line is required for batch " + batch);
        }
        return Math.max(params.lMin(), line);
    }
}
