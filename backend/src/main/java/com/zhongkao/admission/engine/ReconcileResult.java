package com.zhongkao.admission.engine;

import java.util.List;

public record ReconcileResult(List<ReconcileIssue> issues) {
    public int issueCount() {
        return issues.size();
    }

    public boolean clean() {
        return issues.isEmpty();
    }
}
