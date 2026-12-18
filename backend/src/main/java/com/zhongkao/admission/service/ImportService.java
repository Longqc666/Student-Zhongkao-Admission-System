package com.zhongkao.admission.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.HighSchool;
import com.zhongkao.admission.domain.JuniorSchool;
import com.zhongkao.admission.domain.Plan;
import com.zhongkao.admission.domain.PlanCategory;
import com.zhongkao.admission.domain.Qualification;
import com.zhongkao.admission.domain.RunParams;
import com.zhongkao.admission.domain.Student;
import com.zhongkao.admission.domain.Volunteer;
import com.zhongkao.admission.repository.DatasetRepository;
import com.zhongkao.admission.support.Exceptions;
import com.zhongkao.admission.support.Hashes;
import com.zhongkao.admission.validation.DatasetValidator;
import com.zhongkao.admission.validation.ValidationResult;
import com.zhongkao.admission.web.dto.HighSchoolDto;
import com.zhongkao.admission.web.dto.ImportRequest;
import com.zhongkao.admission.web.dto.ImportResult;
import com.zhongkao.admission.web.dto.JuniorSchoolDto;
import com.zhongkao.admission.web.dto.PlanDto;
import com.zhongkao.admission.web.dto.QualificationDto;
import com.zhongkao.admission.web.dto.StudentDto;
import com.zhongkao.admission.web.dto.ValidationResponse;
import com.zhongkao.admission.web.dto.VolunteerDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class ImportService {
    private static final Comparator<String> STRING_ORDER = Comparator.nullsFirst(String::compareTo);
    private static final Comparator<Integer> INTEGER_ORDER = Comparator.nullsFirst(Integer::compareTo);
    private static final Comparator<Boolean> BOOLEAN_ORDER = Comparator.nullsFirst(Boolean::compareTo);
    private static final Comparator<HighSchoolDto> HIGH_SCHOOL_ORDER = Comparator
            .comparing(HighSchoolDto::code, STRING_ORDER)
            .thenComparing(HighSchoolDto::name, STRING_ORDER)
            .thenComparing(HighSchoolDto::type, STRING_ORDER)
            .thenComparing(HighSchoolDto::admitBatch, INTEGER_ORDER)
            .thenComparing(HighSchoolDto::totalPlan, INTEGER_ORDER)
            .thenComparing(HighSchoolDto::selfEnrollQualified, BOOLEAN_ORDER);
    private static final Comparator<JuniorSchoolDto> JUNIOR_SCHOOL_ORDER = Comparator
            .comparing(JuniorSchoolDto::code, STRING_ORDER)
            .thenComparing(JuniorSchoolDto::name, STRING_ORDER);
    private static final Comparator<StudentDto> STUDENT_ORDER = Comparator
            .comparing(StudentDto::code, STRING_ORDER)
            .thenComparing(StudentDto::name, STRING_ORDER)
            .thenComparing(StudentDto::juniorCode, STRING_ORDER)
            .thenComparing(StudentDto::totalScore, INTEGER_ORDER)
            .thenComparing(StudentDto::tieNo, INTEGER_ORDER);
    private static final Comparator<PlanDto> PLAN_ORDER = Comparator
            .comparing(PlanDto::code, STRING_ORDER)
            .thenComparing(PlanDto::year, INTEGER_ORDER)
            .thenComparing(PlanDto::schoolCode, STRING_ORDER)
            .thenComparing(PlanDto::batch, INTEGER_ORDER)
            .thenComparing(PlanDto::category, STRING_ORDER)
            .thenComparing(PlanDto::juniorCode, STRING_ORDER)
            .thenComparing(PlanDto::initialQuota, INTEGER_ORDER)
            .thenComparing(PlanDto::controlLine, INTEGER_ORDER);
    private static final Comparator<QualificationDto> QUALIFICATION_ORDER = Comparator
            .comparing(QualificationDto::schoolCode, STRING_ORDER)
            .thenComparing(QualificationDto::studentCode, STRING_ORDER)
            .thenComparing(QualificationDto::qualified, BOOLEAN_ORDER)
            .thenComparing(QualificationDto::examRank, INTEGER_ORDER);
    private static final Comparator<VolunteerDto> VOLUNTEER_ORDER = Comparator
            .comparing(VolunteerDto::studentCode, STRING_ORDER)
            .thenComparing(VolunteerDto::year, INTEGER_ORDER)
            .thenComparing(VolunteerDto::batch, INTEGER_ORDER)
            .thenComparing(VolunteerDto::seq, INTEGER_ORDER)
            .thenComparing(VolunteerDto::schoolCode, STRING_ORDER);

    private final DatasetRepository datasetRepository;
    private final DatasetValidator validator;
    private final ObjectMapper objectMapper;

    public ImportService(DatasetRepository datasetRepository, DatasetValidator validator,
                         ObjectMapper objectMapper) {
        this.datasetRepository = datasetRepository;
        this.validator = validator;
        this.objectMapper = objectMapper;
    }

    public ValidationResponse validate(ImportRequest request) {
        Prepared prepared = prepare(request);
        ValidationResult result = prepared.validation();
        return new ValidationResponse(result.valid(), result.errors(), result.warnings());
    }

    @Transactional
    public ImportResult importData(ImportRequest request) {
        Prepared prepared = prepare(request);
        ValidationResult validation = prepared.validation();
        if (!validation.valid()) {
            throw Exceptions.invalid("导入校验失败", validation.errors());
        }
        Dataset dataset = prepared.dataset();
        boolean inserted = datasetRepository.insertDataset(prepared.dataVersion(), prepared.year(), dataset);
        // 首次写入也必须返回数据库中的真实 id，不能把 prepare 阶段的临时 id 暴露给调用方。
        Dataset stored = datasetRepository.load(prepared.dataVersion());
        return new ImportResult(prepared.dataVersion(), prepared.source(),
                stored.highSchools().size(), stored.juniorSchools().size(),
                stored.students().size(), stored.plans().size(),
                stored.volunteers().size(), !inserted);
    }

    private Prepared prepare(ImportRequest request) {
        if (request == null) {
            throw Exceptions.invalid("请求体不能为空", Map.of());
        }
        RunParams params = RunParams.of(request.g1(), request.delta(), request.l(), request.maxScore());
        int year = request.year() == null ? inferYear(request) : request.year();
        List<HighSchool> highs = new ArrayList<>();
        Map<String, Long> highIds = new HashMap<>();
        long highId = 1;
        for (HighSchoolDto dto : request.highSchoolsOrEmpty()) {
            if (dto == null) {
                continue;
            }
            long id = highId++;
            highIds.put(dto.code(), id);
            highs.add(new HighSchool(id, text(dto.code()), text(dto.name()), text(dto.type()),
                    intOrZero(dto.admitBatch()), intOrZero(dto.totalPlan()),
                    Boolean.TRUE.equals(dto.selfEnrollQualified())));
        }
        List<JuniorSchool> juniors = new ArrayList<>();
        Map<String, Long> juniorIds = new HashMap<>();
        long juniorId = 1000;
        for (JuniorSchoolDto dto : request.juniorSchoolsOrEmpty()) {
            if (dto == null) {
                continue;
            }
            long id = juniorId++;
            juniorIds.put(dto.code(), id);
            juniors.add(new JuniorSchool(id, text(dto.code()), text(dto.name())));
        }
        List<Student> students = new ArrayList<>();
        Map<String, Long> studentIds = new HashMap<>();
        long studentId = 10_000;
        for (StudentDto dto : request.studentsOrEmpty()) {
            if (dto == null) {
                continue;
            }
            long id = studentId++;
            studentIds.put(dto.code(), id);
            students.add(new Student(id, text(dto.code()), text(dto.name()),
                    juniorIds.getOrDefault(dto.juniorCode(), -1L),
                    intOrZero(dto.totalScore()), intOrZero(dto.tieNo())));
        }
        List<Plan> plans = new ArrayList<>();
        long planId = 100_000;
        for (PlanDto dto : request.plansOrEmpty()) {
            if (dto == null) {
                continue;
            }
            long id = planId++;
            plans.add(new Plan(id, text(dto.code()),
                    dto.year() == null ? year : dto.year(),
                    highIds.getOrDefault(dto.schoolCode(), -1L),
                    intOrZero(dto.batch()), category(dto.category()),
                    dto.juniorCode() == null ? null : juniorIds.getOrDefault(dto.juniorCode(), -1L),
                    intOrZero(dto.initialQuota()), dto.controlLine()));
        }
        List<Qualification> qualifications = new ArrayList<>();
        for (QualificationDto dto : request.qualificationsOrEmpty()) {
            if (dto == null) {
                continue;
            }
            qualifications.add(new Qualification(
                    highIds.getOrDefault(dto.schoolCode(), -1L),
                    studentIds.getOrDefault(dto.studentCode(), -1L),
                    Boolean.TRUE.equals(dto.qualified()), dto.examRank()));
        }
        List<Volunteer> volunteers = new ArrayList<>();
        for (VolunteerDto dto : request.volunteersOrEmpty()) {
            if (dto == null) {
                continue;
            }
            volunteers.add(new Volunteer(
                    dto.year() == null ? year : dto.year(),
                    studentIds.getOrDefault(dto.studentCode(), -1L),
                    intOrZero(dto.batch()), intOrZero(dto.seq()),
                    highIds.getOrDefault(dto.schoolCode(), -1L)));
        }
        String source = request.source() == null || request.source().isBlank() ? "IMPORT" : request.source();
        String dataVersion = hash(request);
        Dataset dataset = new Dataset(dataVersion, year, source, highs, juniors, students, plans,
                qualifications, volunteers);
        ValidationResult validation = validator.validate(dataset, params, year);
        return new Prepared(dataset, validation, source, dataVersion, year, params);
    }

    private int inferYear(ImportRequest request) {
        return request.plansOrEmpty().stream()
                .filter(p -> p != null && p.year() != null)
                .mapToInt(PlanDto::year)
                .max()
                .orElseGet(() -> request.volunteersOrEmpty().stream()
                        .filter(v -> v != null && v.year() != null)
                        .mapToInt(VolunteerDto::year)
                        .max()
                        .orElse(2026));
    }

    /**
     * 五张主数据表内容的规范化摘要；不包含 source 与运行参数，保证同内容同版本（DB-01 v1.4）。
     */
    private String hash(ImportRequest request) {
        try {
            Map<String, Object> canonical = new LinkedHashMap<>();
            canonical.put("highSchools", sorted(request.highSchoolsOrEmpty(), HIGH_SCHOOL_ORDER));
            canonical.put("juniorSchools", sorted(request.juniorSchoolsOrEmpty(), JUNIOR_SCHOOL_ORDER));
            canonical.put("students", sorted(request.studentsOrEmpty(), STUDENT_ORDER));
            canonical.put("plans", sorted(request.plansOrEmpty(), PLAN_ORDER));
            canonical.put("qualifications", sorted(request.qualificationsOrEmpty(), QUALIFICATION_ORDER));
            canonical.put("volunteers", sorted(request.volunteersOrEmpty(), VOLUNTEER_ORDER));
            return Hashes.sha256(objectMapper.writeValueAsString(canonical));
        } catch (Exception exception) {
            throw new IllegalStateException("无法计算导入摘要", exception);
        }
    }

    /** 同一内容只与行序无关：按业务键排序后再摘要，忽略 prepare 同样会跳过的空行。 */
    private <T> List<T> sorted(List<T> rows, Comparator<T> order) {
        List<T> copy = new ArrayList<>();
        for (T row : rows) {
            if (row != null) {
                copy.add(row);
            }
        }
        copy.sort(order);
        return copy;
    }

    private String text(String value) {
        return value == null ? "" : value;
    }

    private int intOrZero(Integer value) {
        return value == null ? 0 : value;
    }

    private PlanCategory category(String label) {
        if (label == null) {
            return PlanCategory.UNIFIED;
        }
        for (PlanCategory category : PlanCategory.values()) {
            if (category.name().equalsIgnoreCase(label) || category.label().equals(label)) {
                return category;
            }
        }
        return PlanCategory.UNIFIED;
    }

    private record Prepared(Dataset dataset, ValidationResult validation, String source,
                            String dataVersion, int year, RunParams params) {
    }
}
