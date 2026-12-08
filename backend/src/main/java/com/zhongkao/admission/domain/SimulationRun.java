package com.zhongkao.admission.domain;

import java.time.LocalDateTime;

public record SimulationRun(
        long id,
        String dataVersion,
        int year,
        RunParams params,
        RunStatus status,
        String failureReason,
        LocalDateTime createdAt,
        LocalDateTime completedAt
) {
    public String code() {
        return String.valueOf(id);
    }

    public boolean isCompleted() {
        return status == RunStatus.COMPLETED;
    }
}
