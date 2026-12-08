package com.zhongkao.admission.domain;

public record HighSchool(
        long id,
        String code,
        String name,
        String type,
        int admitBatch,
        int totalPlan,
        boolean selfEnrollQualified
) {
    public boolean isThirdBatch() {
        return admitBatch == 3;
    }

    public boolean isFourthBatch() {
        return admitBatch == 4;
    }
}
