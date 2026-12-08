package com.zhongkao.admission.web.dto;

public record ImportResult(
        String dataVersion,
        String source,
        int highSchoolCount,
        int juniorSchoolCount,
        int studentCount,
        int planCount,
        int volunteerCount,
        boolean reused
) {
}
