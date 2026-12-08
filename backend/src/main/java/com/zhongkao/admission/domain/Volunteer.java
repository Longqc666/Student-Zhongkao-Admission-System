package com.zhongkao.admission.domain;

public record Volunteer(
        int year,
        long studentId,
        int batch,
        int seq,
        long schoolId
) {
}
