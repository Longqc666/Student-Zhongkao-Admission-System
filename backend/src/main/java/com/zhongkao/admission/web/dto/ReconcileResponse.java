package com.zhongkao.admission.web.dto;

import com.zhongkao.admission.engine.ReconcileIssue;

import java.util.List;

public record ReconcileResponse(boolean clean, int issueCount, List<ReconcileIssue> issues) {
}
