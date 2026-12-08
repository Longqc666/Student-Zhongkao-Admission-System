package com.zhongkao.admission.web.dto;

public record PlanDto(
        String code,
        Integer year,
        String schoolCode,
        Integer batch,
        String category,
        String juniorCode,
        Integer initialQuota,
        Integer controlLine
) {
}
