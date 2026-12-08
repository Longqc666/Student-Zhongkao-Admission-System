package com.zhongkao.admission.web.dto;

public record CreateRunRequest(
        String dataVersion,
        Integer year,
        Integer g1,
        Integer delta,
        Integer l,
        Integer maxScore,
        Integer totalBatches,
        Boolean forceNew
) {
}
