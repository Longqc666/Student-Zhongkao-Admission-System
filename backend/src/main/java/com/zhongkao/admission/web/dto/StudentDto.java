package com.zhongkao.admission.web.dto;

public record StudentDto(
        String code,
        String name,
        String juniorCode,
        Integer totalScore,
        Integer tieNo
) {
}
