package com.zhongkao.admission.engine;

public record TransferRecord(
        long sourcePlanId,
        long targetPlanId,
        int sourceBatch,
        int qty,
        String idempotencyKey
) {
}
