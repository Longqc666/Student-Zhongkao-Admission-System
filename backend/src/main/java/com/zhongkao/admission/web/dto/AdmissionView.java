package com.zhongkao.admission.web.dto;

public record AdmissionView(
        long studentId,
        String studentCode,
        String studentName,
        long planId,
        String planCode,
        String schoolCode,
        String schoolName,
        int batch,
        int seq,
        long orderNo,
        int score,
        int tieNo
) {
}
