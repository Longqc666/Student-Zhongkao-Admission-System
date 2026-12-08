package com.zhongkao.admission.service;

import com.zhongkao.admission.repository.ImportRequestRepository;
import com.zhongkao.admission.support.ApiException;
import com.zhongkao.admission.support.CsvReader;
import com.zhongkao.admission.support.Hashes;
import com.zhongkao.admission.validation.ValidationIssue;
import com.zhongkao.admission.web.dto.CsvImportResult;
import com.zhongkao.admission.web.dto.CsvImportResult.ImportError;
import com.zhongkao.admission.web.dto.HighSchoolDto;
import com.zhongkao.admission.web.dto.ImportRequest;
import com.zhongkao.admission.web.dto.ImportResult;
import com.zhongkao.admission.web.dto.JuniorSchoolDto;
import com.zhongkao.admission.web.dto.PlanDto;
import com.zhongkao.admission.web.dto.QualificationDto;
import com.zhongkao.admission.web.dto.StudentDto;
import com.zhongkao.admission.web.dto.ValidationResponse;
import com.zhongkao.admission.web.dto.VolunteerDto;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 按 docs/接口清单.md §6.3 接收六个 CSV，转成内部 ImportRequest，
 * 并处理 importRequestId 的幂等与冲突。
 */
@Service
public class CsvImportService {
    private static final List<String> REQUIRED = List.of(
            "school.csv", "student.csv", "plan.csv", "qualification.csv", "choice.csv", "rule_param.csv");

    private final ImportService importService;
    private final ImportRequestRepository requestRepository;

    public CsvImportService(ImportService importService, ImportRequestRepository requestRepository) {
        this.importService = importService;
        this.requestRepository = requestRepository;
    }

    public CsvImportResult handle(MultipartFile[] files, String requestId, boolean dryRun) {
        if (requestId == null || requestId.isBlank()) {
            return CsvImportResult.failed(dryRun, null, 0, 0, List.of(
                    ImportError.of(null, null, "importRequestId", "IMPORT_REQUEST_ID_REQUIRED",
                            "ERROR", "importRequestId 必填")));
        }
        Map<String, byte[]> contents;
        try {
            contents = readFiles(files);
        } catch (CsvImportFailure failure) {
            return CsvImportResult.failed(dryRun, requestId, 0, 0, failure.errors);
        } catch (IOException exception) {
            return CsvImportResult.failed(dryRun, requestId, 0, 0, List.of(
                    ImportError.of(null, null, "files", "FILE_READ_FAILED", "ERROR",
                            "读取上传文件失败: " + exception.getMessage())));
        }

        String contentHash = hash(contents);

        if (!dryRun) {
            var existing = requestRepository.find(requestId);
            if (existing.isPresent()) {
                if (!existing.get().contentHash().equals(contentHash)) {
                    throw new ApiException(HttpStatus.CONFLICT, "IMPORT_IDEMPOTENCY_CONFLICT",
                            "importRequestId 已用于另一份内容，拒绝本次导入");
                }
                return CsvImportResult.ok(false, requestId, existing.get().dataVersion(),
                        existing.get().rowCount(), existing.get().warningCount(), 0);
            }
        }

        Parsed parsed;
        try {
            parsed = toRequest(contents);
        } catch (CsvImportFailure failure) {
            return CsvImportResult.failed(dryRun, requestId, 0, 0, failure.errors);
        }
        ImportRequest request = parsed.request();

        int rows = request.studentsOrEmpty().size() + request.plansOrEmpty().size()
                + request.volunteersOrEmpty().size() + request.qualificationsOrEmpty().size()
                + request.highSchoolsOrEmpty().size() + request.juniorSchoolsOrEmpty().size();

        if (dryRun) {
            ValidationResponse validation = importService.validate(request);
            List<ImportError> errors = mapErrors(validation.errors(), parsed);
            int warnings = validation.warnings().size();
            if (!validation.valid()) {
                return CsvImportResult.failed(true, requestId, rows, warnings, errors);
            }
            return CsvImportResult.ok(true, requestId, null, rows, warnings, rows);
        }

        try {
            ImportResult result = importService.importData(request);
            requestRepository.save(requestId, contentHash, result.dataVersion(), rows, 0);
            return CsvImportResult.ok(false, requestId, result.dataVersion(), rows, 0, 0);
        } catch (ApiException exception) {
            List<ImportError> errors = mapDetails(exception.details(), parsed);
            return CsvImportResult.failed(false, requestId, rows, 0, errors);
        }
    }

    private Map<String, byte[]> readFiles(MultipartFile[] files) throws IOException, CsvImportFailure {
        if (files == null || files.length == 0) {
            throw new CsvImportFailure(List.of(ImportError.of(null, null, "files", "FILES_REQUIRED",
                    "ERROR", "files[] 不能为空")));
        }
        Map<String, byte[]> contents = new LinkedHashMap<>();
        for (MultipartFile file : files) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
            name = name.replace('\\', '/');
            name = name.substring(name.lastIndexOf('/') + 1).toLowerCase();
            contents.put(name, file.getBytes());
        }
        List<ImportError> errors = new ArrayList<>();
        for (String required : REQUIRED) {
            if (!contents.containsKey(required)) {
                errors.add(ImportError.of(required, null, "file", "FILE_MISSING", "ERROR",
                        "缺少必需文件: " + required));
            }
        }
        if (!errors.isEmpty()) {
            throw new CsvImportFailure(errors);
        }
        return contents;
    }

    private Parsed toRequest(Map<String, byte[]> contents) throws CsvImportFailure {
        List<ImportError> errors = new ArrayList<>();
        List<Map<String, String>> schoolRows = rows(contents, "school.csv", errors);
        List<Map<String, String>> studentRows = rows(contents, "student.csv", errors);
        List<Map<String, String>> planRows = rows(contents, "plan.csv", errors);
        List<Map<String, String>> qualificationRows = rows(contents, "qualification.csv", errors);
        List<Map<String, String>> choiceRows = rows(contents, "choice.csv", errors);
        List<Map<String, String>> ruleRows = rows(contents, "rule_param.csv", errors);
        if (!errors.isEmpty()) {
            throw new CsvImportFailure(errors);
        }
        if (ruleRows.isEmpty()) {
            throw new CsvImportFailure(List.of(ImportError.of("rule_param.csv", null, "row",
                    "RULE_PARAM_EMPTY", "ERROR", "rule_param.csv 至少需要一行运行参数")));
        }

        Map<String, String> rule = ruleRows.get(0);
        int year = integer(rule, "year", "rule_param.csv", 1, errors);
        int l = integer(rule, "l_min", "rule_param.csv", 1, errors);
        int g1 = integer(rule, "g1", "rule_param.csv", 1, errors);
        int delta = integer(rule, "delta", "rule_param.csv", 1, errors);
        int scoreMax = integer(rule, "score_max", "rule_param.csv", 1, errors);

        Map<String, Integer> planTotals = new HashMap<>();
        Map<String, Integer> totalCapacities = new HashMap<>();
        Map<String, Integer> totalRowNos = new HashMap<>();
        Map<String, Integer> subPlanTotals = new HashMap<>();
        Map<String, Integer> planRowByCode = new HashMap<>();
        for (int i = 0; i < planRows.size(); i++) {
            Map<String, String> row = planRows.get(i);
            String school = text(row, "school_no");
            if (isBatch2TotalRow(row)) {
                totalCapacities.put(school, integer(row, "capacity", "plan.csv", i + 2, errors));
                totalRowNos.put(school, i + 2);
                continue;
            }
            int capacity = integer(row, "capacity", "plan.csv", i + 2, errors);
            planTotals.merge(school, capacity, Integer::sum);
            if ("2".equals(text(row, "batch").trim())) {
                subPlanTotals.merge(school, capacity, Integer::sum);
            }
            planRowByCode.put(planCode(row), i + 2);
        }
        for (Map.Entry<String, Integer> total : totalCapacities.entrySet()) {
            int sub = subPlanTotals.getOrDefault(total.getKey(), 0);
            if (total.getValue() != sub) {
                errors.add(ImportError.of("plan.csv", totalRowNos.get(total.getKey()), "capacity", "V-08",
                        "ERROR", "第二批总额 " + total.getValue() + " != 各初中子计划合计 " + sub,
                        total.getKey()));
            }
        }

        List<HighSchoolDto> highs = new ArrayList<>();
        List<JuniorSchoolDto> juniors = new ArrayList<>();
        Map<String, Integer> schoolRowByCode = new HashMap<>();
        for (int i = 0; i < schoolRows.size(); i++) {
            Map<String, String> row = schoolRows.get(i);
            String code = text(row, "school_no");
            schoolRowByCode.put(code, i + 2);
            String name = text(row, "name");
            String type = text(row, "school_type");
            if ("JUNIOR".equalsIgnoreCase(type)) {
                juniors.add(new JuniorSchoolDto(code, name));
            } else {
                boolean has3 = flag(row, "has_batch3");
                int admitBatch = has3 ? 3 : 4;
                highs.add(new HighSchoolDto(code, name, type, admitBatch,
                        planTotals.getOrDefault(code, 0), flag(row, "has_batch1")));
            }
        }

        List<StudentDto> students = new ArrayList<>();
        Map<String, Integer> studentRowByCode = new HashMap<>();
        for (int i = 0; i < studentRows.size(); i++) {
            Map<String, String> row = studentRows.get(i);
            String code = text(row, "student_no");
            studentRowByCode.put(code, i + 2);
            students.add(new StudentDto(code, text(row, "name"),
                    text(row, "junior_school_no"), integer(row, "total_score", "student.csv", i + 2, errors),
                    integer(row, "tie_seq", "student.csv", i + 2, errors)));
        }

        List<PlanDto> plans = new ArrayList<>();
        for (Map<String, String> row : planRows) {
            if (isBatch2TotalRow(row)) {
                continue;
            }
            String school = text(row, "school_no");
            int batch = integer(row, "batch", "plan.csv", 0, errors);
            String category = text(row, "category");
            String junior = blankToNull(text(row, "junior_school_no"));
            plans.add(new PlanDto(planCode(row), integer(row, "year", "plan.csv", 0, errors), school,
                    batch, category, junior, integer(row, "capacity", "plan.csv", 0, errors),
                    optionalInteger(row, "control_line", "plan.csv", errors)));
        }

        List<QualificationDto> qualifications = new ArrayList<>();
        Map<String, Integer> qualificationRowByStudent = new HashMap<>();
        for (int i = 0; i < qualificationRows.size(); i++) {
            Map<String, String> row = qualificationRows.get(i);
            qualificationRowByStudent.put(text(row, "student_no"), i + 2);
            qualifications.add(new QualificationDto(text(row, "school_no"), text(row, "student_no"),
                    true, integer(row, "exam_rank", "qualification.csv", i + 2, errors)));
        }

        List<VolunteerDto> volunteers = new ArrayList<>();
        Map<String, Integer> choiceRowByStudent = new HashMap<>();
        for (int i = 0; i < choiceRows.size(); i++) {
            Map<String, String> row = choiceRows.get(i);
            choiceRowByStudent.putIfAbsent(text(row, "student_no"), i + 2);
            volunteers.add(new VolunteerDto(text(row, "student_no"),
                    integer(row, "year", "choice.csv", i + 2, errors),
                    integer(row, "batch", "choice.csv", i + 2, errors),
                    integer(row, "seq", "choice.csv", i + 2, errors),
                    text(row, "target_school_no")));
        }

        if (!errors.isEmpty()) {
            throw new CsvImportFailure(errors);
        }
        ImportRequest request = new ImportRequest("CSV", year, g1, delta, l, scoreMax,
                highs, juniors, students, plans, qualifications, volunteers);
        return new Parsed(request, schoolRowByCode, studentRowByCode, planRowByCode,
                qualificationRowByStudent, choiceRowByStudent);
    }

    private List<Map<String, String>> rows(Map<String, byte[]> contents, String name,
                                            List<ImportError> errors) {
        try {
            return CsvReader.read(contents.get(name));
        } catch (RuntimeException exception) {
            errors.add(ImportError.of(name, null, null, "CSV_PARSE_ERROR", "ERROR",
                    "解析失败: " + exception.getMessage()));
            return List.of();
        }
    }

    private List<ImportError> mapErrors(List<ValidationIssue> issues, Parsed parsed) {
        List<ImportError> errors = new ArrayList<>();
        for (ValidationIssue issue : issues) {
            errors.add(mapError(issue, parsed));
        }
        return errors;
    }

    private ImportError mapError(ValidationIssue issue, Parsed parsed) {
        String file = switch (String.valueOf(issue.entityType())) {
            case "highSchool", "school" -> "school.csv";
            case "student", "candidate" -> "student.csv";
            case "plan" -> "plan.csv";
            case "qualification" -> "qualification.csv";
            case "volunteer", "choice" -> "choice.csv";
            default -> null;
        };
        Integer row = null;
        if (file != null && issue.entityCode() != null) {
            row = switch (file) {
                case "school.csv" -> parsed.schoolRowByCode().get(issue.entityCode());
                case "student.csv" -> parsed.studentRowByCode().get(issue.entityCode());
                case "plan.csv" -> parsed.planRowByCode().get(issue.entityCode());
                case "qualification.csv" -> parsed.qualificationRowByStudent().get(issue.entityCode());
                case "choice.csv" -> parsed.choiceRowByStudent().get(issue.entityCode());
                default -> null;
            };
        }
        String field = translateField(file, issue.field());
        return ImportError.of(file, row, field, issue.code(), issue.severity(), issue.message(),
                issue.entityCode());
    }

    private String translateField(String file, String field) {
        if (field == null || file == null) {
            return field;
        }
        return switch (file + ":" + field) {
            case "student.csv:totalScore" -> "total_score";
            case "student.csv:tieNo" -> "tie_seq";
            case "student.csv:juniorId", "student.csv:juniorCode" -> "junior_school_no";
            case "plan.csv:initialQuota" -> "capacity";
            case "plan.csv:controlLine" -> "control_line";
            case "plan.csv:juniorId", "plan.csv:juniorCode" -> "junior_school_no";
            case "qualification.csv:examRank" -> "exam_rank";
            case "choice.csv:schoolId", "volunteer.csv:schoolId" -> "target_school_no";
            case "school.csv:totalPlan" -> "capacity";
            case "school.csv:admitBatch" -> "has_batch3";
            case "school.csv:selfEnrollQualified" -> "has_batch1";
            default -> field;
        };
    }

    @SuppressWarnings("unchecked")
    private List<ImportError> mapDetails(Object details, Parsed parsed) {
        if (details instanceof List<?> list) {
            List<ImportError> errors = new ArrayList<>();
            for (Object item : list) {
                if (item instanceof ValidationIssue issue) {
                    errors.add(mapError(issue, parsed));
                }
            }
            return errors;
        }
        return List.of(ImportError.of(null, null, null, "IMPORT_FAILED", "ERROR",
                "导入失败"));
    }

    private String hash(Map<String, byte[]> contents) {
        StringBuilder builder = new StringBuilder();
        contents.keySet().stream().sorted().forEach(name -> {
            builder.append(name).append(':').append(Hashes.sha256(
                    new String(contents.get(name), java.nio.charset.StandardCharsets.UTF_8))).append('\n');
        });
        return Hashes.sha256(builder.toString());
    }

    private String text(Map<String, String> row, String field) {
        return row.getOrDefault(field, "");
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private String planCode(Map<String, String> row) {
        String school = text(row, "school_no");
        int batch = parseIntOrZero(row.get("batch"));
        String category = text(row, "category");
        String junior = blankToNull(text(row, "junior_school_no"));
        return school + "-" + batch + "-" + category + (junior == null ? "" : "-" + junior);
    }

    private int parseIntOrZero(String value) {
        try {
            return Integer.parseInt(value == null ? "" : value.trim());
        } catch (NumberFormatException exception) {
            return 0;
        }
    }

    /** 第二批总额行：batch=2 且没有 junior_school_no，只用于校验子计划之和，不落成计划。 */
    private boolean isBatch2TotalRow(Map<String, String> row) {
        String batch = text(row, "batch");
        String junior = text(row, "junior_school_no");
        return "2".equals(batch.trim()) && (junior == null || junior.isBlank());
    }

    private boolean flag(Map<String, String> row, String field) {
        String value = text(row, field);
        return "1".equals(value) || "true".equalsIgnoreCase(value);
    }

    private int integer(Map<String, String> row, String field, String file, int rowNo,
                        List<ImportError> errors) {
        Integer value = optionalInteger(row, field, file, errors);
        if (value == null) {
            errors.add(ImportError.of(file, rowNo, field, "FIELD_REQUIRED", "ERROR",
                    file + " 缺少字段: " + field));
            return 0;
        }
        return value;
    }

    private Integer optionalInteger(Map<String, String> row, String field, String file,
                                     List<ImportError> errors) {
        String raw = text(row, field);
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException exception) {
            errors.add(ImportError.of(file, null, field, "FIELD_NOT_INTEGER", "ERROR",
                    "字段不是整数: " + field + "=" + raw));
            return null;
        }
    }

    private record Parsed(ImportRequest request,
                          Map<String, Integer> schoolRowByCode,
                          Map<String, Integer> studentRowByCode,
                          Map<String, Integer> planRowByCode,
                          Map<String, Integer> qualificationRowByStudent,
                          Map<String, Integer> choiceRowByStudent) {
    }

    private static final class CsvImportFailure extends Exception {
        private final List<ImportError> errors;

        private CsvImportFailure(List<ImportError> errors) {
            this.errors = errors;
        }
    }
}
