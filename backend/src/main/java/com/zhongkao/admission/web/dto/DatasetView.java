package com.zhongkao.admission.web.dto;

public record DatasetView(
        String dataVersion,
        String source,
        int studentCount,
        int highSchoolCount,
        int planCount,
        java.time.LocalDateTime createdAt
) {
}
