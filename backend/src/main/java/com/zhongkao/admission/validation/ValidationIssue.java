package com.zhongkao.admission.validation;

public record ValidationIssue(
        String severity,
        String code,
        String entityType,
        String entityCode,
        String field,
        String message
) {
    public static ValidationIssue error(String code, String entityType, String entityCode, String field, String message) {
        return new ValidationIssue("ERROR", code, entityType, entityCode, field, message);
    }

    public static ValidationIssue warning(String code, String entityType, String entityCode, String field, String message) {
        return new ValidationIssue("WARN", code, entityType, entityCode, field, message);
    }
}
