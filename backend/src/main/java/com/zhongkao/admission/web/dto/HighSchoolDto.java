package com.zhongkao.admission.web.dto;

public record HighSchoolDto(
        String code,
        String name,
        String type,
        Integer admitBatch,
        Integer totalPlan,
        Boolean selfEnrollQualified
) {
}
