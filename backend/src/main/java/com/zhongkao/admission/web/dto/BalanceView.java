package com.zhongkao.admission.web.dto;

public record BalanceView(
        long planId,
        String planCode,
        int batch,
        String schoolCode,
        String schoolName,
        String juniorCode,
        String juniorName,
        int initialQuota,
        int transferIn,
        int transferOut,
        int admitted,
        int remain
) {
}
