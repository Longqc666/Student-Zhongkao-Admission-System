package com.zhongkao.admission.engine;

public record AdmissionRecord(
        long studentId,
        long planId,
        int batch,
        int seq,
        long orderNo,
        int score,
        int tieNo
) {
}
