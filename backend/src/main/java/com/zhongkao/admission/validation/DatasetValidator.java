package com.zhongkao.admission.validation;

import com.zhongkao.admission.domain.Batch;
import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.HighSchool;
import com.zhongkao.admission.domain.JuniorSchool;
import com.zhongkao.admission.domain.Plan;
import com.zhongkao.admission.domain.PlanCategory;
import com.zhongkao.admission.domain.Qualification;
import com.zhongkao.admission.domain.RunParams;
import com.zhongkao.admission.domain.Student;
import com.zhongkao.admission.domain.Volunteer;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public final class DatasetValidator {
    public ValidationResult validate(Dataset dataset, RunParams params, int year) {
        List<ValidationIssue> issues = new ArrayList<>();
        checkVersionsNotEmpty(dataset, issues);
        checkSchoolCodes(dataset, issues);
        checkHighSchools(dataset, issues);
        checkStudents(dataset, params, issues);
        checkQualifications(dataset, issues);
        checkPlans(dataset, params, year, issues);
        checkVolunteers(dataset, year, issues);
        checkPlanDecomposition(dataset, issues);
        return ValidationResult.of(issues);
    }

    private void checkVersionsNotEmpty(Dataset dataset, List<ValidationIssue> issues) {
        if (dataset.highSchools().isEmpty()) {
            issues.add(ValidationIssue.error("V-01", "dataset", "-", "highSchools", "高中列表为空"));
        }
        if (dataset.juniorSchools().isEmpty()) {
            issues.add(ValidationIssue.error("V-01", "dataset", "-", "juniorSchools", "初中列表为空"));
        }
        if (dataset.students().isEmpty()) {
            issues.add(ValidationIssue.error("V-01", "dataset", "-", "students", "考生列表为空"));
        }
    }

    private void checkSchoolCodes(Dataset dataset, List<ValidationIssue> issues) {
        Set<String> highCodes = new HashSet<>();
        for (HighSchool school : dataset.highSchools()) {
            if (!highCodes.add(school.code())) {
                issues.add(ValidationIssue.error("V-01", "highSchool", school.code(), "code", "高中编号重复"));
            }
        }
        Set<String> juniorCodes = new HashSet<>();
        for (JuniorSchool school : dataset.juniorSchools()) {
            if (!juniorCodes.add(school.code()) || highCodes.contains(school.code())) {
                issues.add(ValidationIssue.error("V-01", "juniorSchool", school.code(), "code", "学校编号重复"));
            }
        }
    }

    private void checkHighSchools(Dataset dataset, List<ValidationIssue> issues) {
        for (HighSchool school : dataset.highSchools()) {
            if (school.admitBatch() != 3 && school.admitBatch() != 4) {
                issues.add(ValidationIssue.error("V-05", "highSchool", school.code(), "admitBatch",
                        "统招接收批次只能是 3 或 4"));
            }
            if (school.totalPlan() < 0) {
                issues.add(ValidationIssue.error("V-02", "highSchool", school.code(), "totalPlan",
                        "总计划不能为负数"));
            }
            if (school.admitBatch() == 4 && school.selfEnrollQualified()) {
                issues.add(ValidationIssue.error("V-05", "highSchool", school.code(), "selfEnrollQualified",
                        "第四批高中不能有自主招生资格"));
            }
        }
    }

    private void checkStudents(Dataset dataset, RunParams params, List<ValidationIssue> issues) {
        Set<String> codes = new HashSet<>();
        Map<Integer, Set<Integer>> tiesByScore = new HashMap<>();
        for (Student student : dataset.students()) {
            if (!codes.add(student.code())) {
                issues.add(ValidationIssue.error("V-01", "student", student.code(), "code", "考生编号重复"));
            }
            if (dataset.juniorSchool(student.juniorId()) == null) {
                issues.add(ValidationIssue.error("V-01", "student", student.code(), "juniorCode",
                        "所属初中不存在"));
            }
            if (student.totalScore() < 0 || student.totalScore() > params.maxScore()) {
                issues.add(ValidationIssue.error("V-02", "student", student.code(), "totalScore",
                        "总分必须在 0～" + params.maxScore()));
            }
            if (student.tieNo() <= 0) {
                issues.add(ValidationIssue.error("V-02", "student", student.code(), "tieNo",
                        "同分序号必须为正整数"));
            }
            Set<Integer> ties = tiesByScore.computeIfAbsent(student.totalScore(), key -> new HashSet<>());
            if (!ties.add(student.tieNo())) {
                issues.add(ValidationIssue.error("V-03", "student", student.code(), "tieNo",
                        "同一总分内同分序号重复: " + student.totalScore() + "/" + student.tieNo()));
            }
        }
    }

    private void checkQualifications(Dataset dataset, List<ValidationIssue> issues) {
        Set<String> keys = new HashSet<>();
        Map<Long, Set<Integer>> ranksBySchool = new HashMap<>();
        for (Qualification qualification : dataset.qualifications()) {
            if (dataset.highSchool(qualification.schoolId()) == null
                    || dataset.student(qualification.studentId()) == null) {
                issues.add(ValidationIssue.error("V-01", "qualification",
                        qualification.schoolId() + "-" + qualification.studentId(), "ref",
                        "资格关联的高中或考生不存在"));
                continue;
            }
            String key = qualification.schoolId() + ":" + qualification.studentId();
            if (!keys.add(key)) {
                issues.add(ValidationIssue.error("V-01", "qualification", key, "ref", "资格记录重复"));
            }
            if (qualification.qualified()) {
                if (qualification.examRank() == null || qualification.examRank() <= 0) {
                    issues.add(ValidationIssue.error("V-03", "qualification", key, "examRank",
                            "已获资格者考核排名必须为正整数"));
                } else {
                    Set<Integer> ranks = ranksBySchool
                            .computeIfAbsent(qualification.schoolId(), k -> new HashSet<>());
                    if (!ranks.add(qualification.examRank())) {
                        issues.add(ValidationIssue.error("V-03", "qualification", key, "examRank",
                                "同一高中考核排名重复: " + qualification.examRank()));
                    }
                }
            } else if (qualification.examRank() != null) {
                issues.add(ValidationIssue.error("V-03", "qualification", key, "examRank",
                        "未获资格者不应填写考核排名"));
            }
        }
    }

    private void checkPlans(Dataset dataset, RunParams params, int year, List<ValidationIssue> issues) {
        Set<String> codes = new HashSet<>();
        Set<String> keys = new HashSet<>();
        for (Plan plan : dataset.plans()) {
            if (!codes.add(plan.code())) {
                issues.add(ValidationIssue.error("V-01", "plan", plan.code(), "code", "计划编号重复"));
            }
            String key = plan.schoolId() + ":" + plan.batch() + ":" + plan.category() + ":" + plan.juniorId();
            if (!keys.add(key)) {
                issues.add(ValidationIssue.error("V-01", "plan", plan.code(), "code",
                        "同一高中、批次、类别及初中的招生计划重复"));
            }
            HighSchool school = dataset.highSchool(plan.schoolId());
            if (school == null) {
                issues.add(ValidationIssue.error("V-01", "plan", plan.code(), "schoolCode", "计划关联高中不存在"));
                continue;
            }
            if (plan.year() != year) {
                issues.add(ValidationIssue.error("V-05", "plan", plan.code(), "year",
                        "计划年度与运行年度不一致"));
            }
            if (plan.batch() < 1 || plan.batch() > 4) {
                issues.add(ValidationIssue.error("V-05", "plan", plan.code(), "batch", "批次只能是 1～4"));
                continue;
            }
            if (!plan.category().matches(plan.batch())) {
                issues.add(ValidationIssue.error("V-05", "plan", plan.code(), "category",
                        "计划类别与批次不匹配"));
            }
            if (plan.initialQuota() < 0) {
                issues.add(ValidationIssue.error("V-02", "plan", plan.code(), "initialQuota",
                        "初始名额不能为负数"));
            }
            if (plan.batch() == Batch.SECOND.code()) {
                if (plan.juniorId() == null) {
                    issues.add(ValidationIssue.error("V-05", "plan", plan.code(), "juniorCode",
                            "第二批子计划必须关联初中"));
                } else if (dataset.juniorSchool(plan.juniorId()) == null) {
                    issues.add(ValidationIssue.error("V-01", "plan", plan.code(), "juniorCode",
                            "第二批子计划关联初中不存在"));
                }
            } else if (plan.juniorId() != null) {
                issues.add(ValidationIssue.error("V-05", "plan", plan.code(), "juniorCode",
                        "只有第二批子计划可以关联初中"));
            }
            if (plan.batch() == 1 || plan.batch() == 2) {
                if (plan.controlLine() == null) {
                    issues.add(ValidationIssue.error("V-07", "plan", plan.code(), "controlLine",
                            "第一、二批计划控制线必填"));
                } else if (plan.controlLine() < params.l()) {
                    issues.add(ValidationIssue.error("V-07", "plan", plan.code(), "controlLine",
                            "计划控制线不得低于 L=" + params.l()));
                }
                if (school.admitBatch() != 3) {
                    issues.add(ValidationIssue.error("V-05", "plan", plan.code(), "batch",
                            "只有第三批高中可以设置第一、二批计划"));
                }
            } else if (plan.controlLine() != null) {
                issues.add(ValidationIssue.error("V-07", "plan", plan.code(), "controlLine",
                        "第三、四批不设逐计划控制线"));
            }
            if (plan.batch() == 3 && school.admitBatch() != 3) {
                issues.add(ValidationIssue.error("V-05", "plan", plan.code(), "batch",
                        "第三批计划只能属于第三批高中"));
            }
            if (plan.batch() == 4 && school.admitBatch() != 4) {
                issues.add(ValidationIssue.error("V-05", "plan", plan.code(), "batch",
                        "第四批计划只能属于第四批高中"));
            }
        }
    }

    private void checkVolunteers(Dataset dataset, int year, List<ValidationIssue> issues) {
        Map<String, List<Volunteer>> groups = new HashMap<>();
        Set<String> seqKeys = new HashSet<>();
        for (Volunteer volunteer : dataset.volunteers()) {
            Student student = dataset.student(volunteer.studentId());
            HighSchool school = dataset.highSchool(volunteer.schoolId());
            if (student == null) {
                issues.add(ValidationIssue.error("V-01", "volunteer",
                        String.valueOf(volunteer.studentId()), "studentCode", "志愿关联考生不存在"));
                continue;
            }
            if (school == null) {
                issues.add(ValidationIssue.error("V-01", "volunteer", student.code(), "schoolCode",
                        "志愿关联高中不存在"));
                continue;
            }
            if (volunteer.year() != year) {
                issues.add(ValidationIssue.error("V-05", "volunteer", student.code(), "year",
                        "志愿年度与运行年度不一致"));
            }
            if (volunteer.batch() < 1 || volunteer.batch() > 4) {
                issues.add(ValidationIssue.error("V-05", "volunteer", student.code(), "batch",
                        "志愿批次只能是 1～4"));
                continue;
            }
            int limit = Batch.of(volunteer.batch()).volunteerLimit();
            if (volunteer.seq() < 1 || volunteer.seq() > limit) {
                issues.add(ValidationIssue.error("V-04", "volunteer", student.code(), "seq",
                        "志愿序号超出该批上限 " + limit));
            }
            String seqKey = student.id() + ":" + volunteer.batch() + ":" + volunteer.seq();
            if (!seqKeys.add(seqKey)) {
                issues.add(ValidationIssue.error("V-04", "volunteer", student.code(), "seq",
                        "同考生同批次志愿序号重复"));
            }
            String groupKey = student.id() + ":" + volunteer.batch();
            groups.computeIfAbsent(groupKey, key -> new ArrayList<>()).add(volunteer);

            boolean schoolBatchValid = (volunteer.batch() == 1 || volunteer.batch() == 2 || volunteer.batch() == 3)
                    ? school.admitBatch() == 3
                    : school.admitBatch() == 4;
            if (!schoolBatchValid) {
                issues.add(ValidationIssue.error("V-05", "volunteer", student.code(), "schoolCode",
                        "志愿批次与高中接收批次不匹配"));
            }
            if (volunteer.batch() == 2) {
                Plan subPlan = findPlan(dataset, year, school.id(), 2, student.juniorId());
                if (subPlan == null) {
                    issues.add(ValidationIssue.warning("V-06", "volunteer", student.code(), "schoolCode",
                            "本校没有该高中的第二批子计划，投档时将记 NO_SUB_PLAN"));
                }
            } else {
                Plan plan = findPlan(dataset, year, school.id(), volunteer.batch(), null);
                if (plan == null) {
                    issues.add(ValidationIssue.error("V-05", "volunteer", student.code(), "schoolCode",
                            "志愿目标在对应批次没有招生计划"));
                }
            }
        }

        for (Map.Entry<String, List<Volunteer>> entry : groups.entrySet()) {
            List<Volunteer> list = entry.getValue();
            list.sort(Comparator.comparingInt(Volunteer::seq));
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).seq() != i + 1) {
                    Student student = dataset.student(list.get(i).studentId());
                    issues.add(ValidationIssue.error("V-04", "volunteer", student.code(), "seq",
                            "志愿序号必须从 1 开始连续，不重复、不跳号"));
                    break;
                }
            }
            Set<Long> targets = new HashSet<>();
            for (Volunteer volunteer : list) {
                if (!targets.add(volunteer.schoolId())) {
                    Student student = dataset.student(volunteer.studentId());
                    issues.add(ValidationIssue.error("V-04", "volunteer", student.code(), "schoolCode",
                            "同一批次重复填报同一高中"));
                }
            }
        }
    }

    private void checkPlanDecomposition(Dataset dataset, List<ValidationIssue> issues) {
        Map<Long, List<Plan>> bySchool = new HashMap<>();
        for (Plan plan : dataset.plans()) {
            bySchool.computeIfAbsent(plan.schoolId(), key -> new ArrayList<>()).add(plan);
        }
        for (HighSchool school : dataset.highSchools()) {
            List<Plan> plans = bySchool.getOrDefault(school.id(), List.of());
            if (school.admitBatch() == 4) {
                int batch4 = plans.stream().filter(p -> p.batch() == 4).mapToInt(Plan::initialQuota).sum();
                if (batch4 != school.totalPlan()) {
                    issues.add(ValidationIssue.error("V-08", "highSchool", school.code(), "totalPlan",
                            "第四批计划 " + batch4 + " != 总计划 " + school.totalPlan()));
                }
                if (plans.stream().anyMatch(p -> p.batch() != 4)) {
                    issues.add(ValidationIssue.error("V-05", "highSchool", school.code(), "plans",
                            "第四批高中不能设置第一、二、三批计划"));
                }
                continue;
            }

            int expectedSelf = school.selfEnrollQualified()
                    ? (int) Math.floor(school.totalPlan() * 0.10)
                    : 0;
            int expectedQuota = (int) Math.floor(school.totalPlan() * 0.50);
            int expectedUnified = school.totalPlan() - expectedSelf - expectedQuota;

            int actualSelf = plans.stream().filter(p -> p.batch() == 1).mapToInt(Plan::initialQuota).sum();
            int actualQuota = plans.stream().filter(p -> p.batch() == 2).mapToInt(Plan::initialQuota).sum();
            int actualUnified = plans.stream().filter(p -> p.batch() == 3).mapToInt(Plan::initialQuota).sum();

            if (actualSelf != expectedSelf) {
                issues.add(ValidationIssue.error("V-08", "highSchool", school.code(), "batch1",
                        "第一批计划 " + actualSelf + " != 按总计划分解 " + expectedSelf));
            }
            if (actualQuota != expectedQuota) {
                issues.add(ValidationIssue.error("V-08", "highSchool", school.code(), "batch2",
                        "第二批子计划之和 " + actualQuota + " != 按总计划分解 " + expectedQuota));
            }
            if (actualUnified != expectedUnified) {
                issues.add(ValidationIssue.error("V-08", "highSchool", school.code(), "batch3",
                        "第三批初始计划 " + actualUnified + " != 按总计划分解 " + expectedUnified));
            }
            if (school.selfEnrollQualified() && plans.stream().noneMatch(p -> p.batch() == 1) && expectedSelf > 0) {
                issues.add(ValidationIssue.error("V-08", "highSchool", school.code(), "batch1",
                        "有自招资格但未设置第一批计划"));
            }
            if (!school.selfEnrollQualified() && plans.stream().anyMatch(p -> p.batch() == 1 && p.initialQuota() > 0)) {
                issues.add(ValidationIssue.error("V-05", "highSchool", school.code(), "batch1",
                        "无自招资格却设置第一批名额"));
            }
        }
    }

    private Plan findPlan(Dataset dataset, int year, long schoolId, int batch, Long juniorId) {
        for (Plan plan : dataset.plans(batch)) {
            if (plan.year() != year || plan.schoolId() != schoolId) {
                continue;
            }
            if (batch == 2) {
                if (plan.juniorId() != null && plan.juniorId().equals(juniorId)) {
                    return plan;
                }
            } else {
                return plan;
            }
        }
        return null;
    }
}
