package com.zhongkao.admission.web.dto;

import java.util.List;

/**
 * 与 docs/接口清单.md §6.3 对齐的导入结果。
 */
public record CsvImportResult(
        boolean success,
        boolean dryRun,
        String code,
        String importId,
        String datasetId,
        ImportSummary summary,
        List<ImportError> errors
) {
    public static CsvImportResult ok(boolean dryRun, String importId, String datasetId,
                                     int rows, int warnings, int wouldInsert) {
        return new CsvImportResult(true, dryRun, null, importId, datasetId,
                new ImportSummary(rows, 0, warnings, wouldInsert), List.of());
    }

    public static CsvImportResult failed(boolean dryRun, String importId, int rows,
                                         int warnings, List<ImportError> errors) {
        return new CsvImportResult(false, dryRun, "IMPORT_VALIDATION_FAILED", importId, null,
                new ImportSummary(rows, errors.size(), warnings, 0), errors);
    }

    public record ImportSummary(int rows, int errors, int warnings, int wouldInsert) {
    }

    public record ImportError(String fileName, Integer row, String field, String code,
                              String severity, String message, String recordKey) {
        public static ImportError of(String fileName, Integer row, String field, String code,
                                     String severity, String message) {
            return new ImportError(fileName, row, field, code, severity, message, null);
        }

        public static ImportError of(String fileName, Integer row, String field, String code,
                                     String severity, String message, String recordKey) {
            return new ImportError(fileName, row, field, code, severity, message, recordKey);
        }
    }
}
