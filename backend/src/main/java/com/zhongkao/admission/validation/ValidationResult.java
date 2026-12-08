package com.zhongkao.admission.validation;

import java.util.ArrayList;
import java.util.List;

public record ValidationResult(List<ValidationIssue> errors, List<ValidationIssue> warnings) {
    public ValidationResult {
        errors = List.copyOf(errors);
        warnings = List.copyOf(warnings);
    }

    public static ValidationResult of(List<ValidationIssue> issues) {
        List<ValidationIssue> errors = new ArrayList<>();
        List<ValidationIssue> warnings = new ArrayList<>();
        for (ValidationIssue issue : issues) {
            if ("ERROR".equals(issue.severity())) {
                errors.add(issue);
            } else {
                warnings.add(issue);
            }
        }
        return new ValidationResult(errors, warnings);
    }

    public boolean valid() {
        return errors.isEmpty();
    }

    public List<ValidationIssue> all() {
        List<ValidationIssue> all = new ArrayList<>(errors);
        all.addAll(warnings);
        return all;
    }
}
