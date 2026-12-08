package com.zhongkao.admission.domain;

public record Qualification(
        long schoolId,
        long studentId,
        boolean qualified,
        Integer examRank
) {
}
