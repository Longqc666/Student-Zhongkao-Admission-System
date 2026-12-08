package com.zhongkao.admission.web.dto;

import com.zhongkao.admission.validation.ValidationIssue;

import java.util.List;

public record ValidationResponse(boolean valid, List<ValidationIssue> errors, List<ValidationIssue> warnings) {
}
