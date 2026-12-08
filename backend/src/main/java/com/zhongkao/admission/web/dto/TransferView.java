package com.zhongkao.admission.web.dto;

import java.time.LocalDateTime;

public record TransferView(
        String sourcePlanCode,
        String targetPlanCode,
        int sourceBatch,
        int qty,
        String idempotencyKey,
        LocalDateTime createdAt
) {
}
