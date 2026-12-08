package com.zhongkao.admission.web.dto;

public record QualificationDto(
        String schoolCode,
        String studentCode,
        Boolean qualified,
        Integer examRank
) {
}
