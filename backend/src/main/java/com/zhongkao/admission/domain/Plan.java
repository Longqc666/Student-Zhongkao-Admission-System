package com.zhongkao.admission.domain;

public record Plan(
        long id,
        String code,
        int year,
        long schoolId,
        int batch,
        PlanCategory category,
        Long juniorId,
        int initialQuota,
        Integer controlLine
) {
    public boolean isSecondBatch() {
        return batch == Batch.SECOND.code();
    }

    public boolean isThirdBatch() {
        return batch == Batch.THIRD.code();
    }

    public int threshold(int l) {
        if (batch == Batch.FIRST.code() || batch == Batch.SECOND.code()) {
            if (controlLine == null) {
                throw new IllegalStateException("第一、二批计划缺少控制线: " + code);
            }
            return Math.max(l, controlLine);
        }
        return l;
    }

    public Long juniorIdOrNull() {
        return juniorId;
    }
}
