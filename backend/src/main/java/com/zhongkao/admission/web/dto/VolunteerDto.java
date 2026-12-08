package com.zhongkao.admission.web.dto;

public record VolunteerDto(
        String studentCode,
        Integer year,
        Integer batch,
        Integer seq,
        String schoolCode
) {
}
