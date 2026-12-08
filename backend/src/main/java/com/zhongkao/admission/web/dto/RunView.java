package com.zhongkao.admission.web.dto;

import java.time.LocalDateTime;

public record RunView(
        String runCode,
        String dataVersion,
        int year,
        int g1,
        int delta,
        int l,
        int maxScore,
        int totalBatches,
        String status,
        int currentBatch,
        String failureReason,
        LocalDateTime createdAt,
        LocalDateTime completedAt
) {
}
