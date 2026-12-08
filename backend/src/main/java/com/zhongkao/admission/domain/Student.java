package com.zhongkao.admission.domain;

public record Student(
        long id,
        String code,
        String name,
        long juniorId,
        int totalScore,
        int tieNo
) {
}
