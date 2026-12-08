package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Batch;
import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.Plan;
import com.zhongkao.admission.domain.Student;
import com.zhongkao.admission.domain.Volunteer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ReconcileService {
    public ReconcileResult reconcile(Dataset dataset, RunState state) {
        List<ReconcileIssue> issues = new ArrayList<>();
        Map<Long, Integer> admissionsByPlan = new HashMap<>();
        Map<Long, AdmissionRecord> admissionByStudent = new HashMap<>();

        for (AdmissionRecord admission : state.admissions()) {
            admissionsByPlan.merge(admission.planId(), 1, Integer::sum);
            if (admissionByStudent.put(admission.studentId(), admission) != null) {
                issues.add(new ReconcileIssue("R5", "student", String.valueOf(admission.studentId()),
                        "同一考生出现多条录取"));
            }
        }

        for (PlanBalance balance : state.balances()) {
            Plan plan = dataset.plan(balance.planId());
            if (plan == null) {
                issues.add(new ReconcileIssue("R1", "plan", String.valueOf(balance.planId()), "余额指向不存在的计划"));
                continue;
            }
            if (balance.initialQuota() < 0 || balance.transferIn() < 0 || balance.transferOut() < 0
                    || balance.admitted() < 0 || balance.remain() < 0) {
                issues.add(new ReconcileIssue("R1", "plan", plan.code(), "余额列存在负数"));
            }
            if (!balance.balanced()) {
                issues.add(new ReconcileIssue("R1", "plan", plan.code(), "余额等式不成立"));
            }
            int detailCount = admissionsByPlan.getOrDefault(plan.id(), 0);
            if (balance.admitted() != detailCount) {
                issues.add(new ReconcileIssue("R2", "plan", plan.code(),
                        "已录取数 " + balance.admitted() + " != 明细数 " + detailCount));
            }
        }

        for (StudentAdmissionState studentState : state.studentStates()) {
            Student student = dataset.student(studentState.studentId());
            if (student == null) {
                issues.add(new ReconcileIssue("R3", "student", String.valueOf(studentState.studentId()),
                        "状态指向不存在的考生"));
                continue;
            }
            AdmissionRecord admission = admissionByStudent.get(student.id());
            if (studentState.admitted() != (admission != null)) {
                issues.add(new ReconcileIssue("R3", "student", student.code(), "考生状态与录取明细不一致"));
                continue;
            }
            if (admission != null) {
                Plan plan = dataset.plan(admission.planId());
                if (plan == null) {
                    issues.add(new ReconcileIssue("R4", "student", student.code(), "录取指向不存在的计划"));
                    continue;
                }
                if (!Integer.valueOf(plan.batch()).equals(studentState.batch())
                        || !Long.valueOf(plan.schoolId()).equals(studentState.schoolId())
                        || !Long.valueOf(plan.id()).equals(studentState.planId())) {
                    issues.add(new ReconcileIssue("R4", "student", student.code(), "考生状态与录取计划/批次不一致"));
                }
                checkAdmissionValid(dataset, student, plan, admission, issues);
            }
        }

        checkTransfers(state, issues);
        checkOrderNo(state, issues);
        return new ReconcileResult(issues);
    }

    private void checkAdmissionValid(Dataset dataset, Student student, Plan plan,
                                     AdmissionRecord admission, List<ReconcileIssue> issues) {
        if (admission.batch() != plan.batch()) {
            issues.add(new ReconcileIssue("R6", "student", student.code(), "录取批次与计划批次不一致"));
        }
        if (admission.score() != student.totalScore() || admission.tieNo() != student.tieNo()) {
            issues.add(new ReconcileIssue("R6", "student", student.code(), "录取分/同分序号与考生不一致"));
        }
        if (plan.batch() == Batch.FIRST.code()) {
            if (!studentQualified(dataset, plan.schoolId(), student.id())) {
                issues.add(new ReconcileIssue("R6", "student", student.code(), "第一批录取但无有效资格"));
            }
        }
        if (plan.batch() == Batch.SECOND.code() && plan.juniorId() != null
                && plan.juniorId() != student.juniorId()) {
            issues.add(new ReconcileIssue("R6", "student", student.code(), "第二批录取跨初中子计划"));
        }
        boolean volunteerExists = false;
        for (Volunteer volunteer : dataset.volunteers(student.id(), plan.batch())) {
            if (volunteer.seq() == admission.seq() && volunteer.schoolId() == plan.schoolId()) {
                volunteerExists = true;
                break;
            }
        }
        if (!volunteerExists) {
            issues.add(new ReconcileIssue("R6", "student", student.code(), "录取没有对应有效志愿"));
        }
    }

    private boolean studentQualified(Dataset dataset, long schoolId, long studentId) {
        var qualification = dataset.qualification(schoolId, studentId);
        return qualification != null && qualification.qualified();
    }

    private void checkTransfers(RunState state, List<ReconcileIssue> issues) {
        Map<Long, Integer> outBySource = new HashMap<>();
        Map<Long, Integer> inByTarget = new HashMap<>();
        Set<String> keys = new HashSet<>();
        for (TransferRecord transfer : state.transferRecords()) {
            if (!keys.add(RunState.transferKey(transfer.sourcePlanId(), transfer.targetPlanId()))) {
                issues.add(new ReconcileIssue("R7", "transfer",
                        transfer.sourcePlanId() + "->" + transfer.targetPlanId(), "结转流水重复"));
            }
            if (transfer.qty() <= 0) {
                issues.add(new ReconcileIssue("R7", "transfer",
                        transfer.sourcePlanId() + "->" + transfer.targetPlanId(), "结转数量必须大于 0"));
            }
            outBySource.merge(transfer.sourcePlanId(), transfer.qty(), Integer::sum);
            inByTarget.merge(transfer.targetPlanId(), transfer.qty(), Integer::sum);
        }
        for (PlanBalance balance : state.balances()) {
            int out = outBySource.getOrDefault(balance.planId(), 0);
            int in = inByTarget.getOrDefault(balance.planId(), 0);
            if (balance.transferOut() != out) {
                issues.add(new ReconcileIssue("R7", "plan", String.valueOf(balance.planId()),
                        "来源转出 " + balance.transferOut() + " != 流水 " + out));
            }
            if (balance.transferIn() != in) {
                issues.add(new ReconcileIssue("R7", "plan", String.valueOf(balance.planId()),
                        "目标转入 " + balance.transferIn() + " != 流水 " + in));
            }
        }
    }

    private void checkOrderNo(RunState state, List<ReconcileIssue> issues) {
        List<AdmissionRecord> sorted = new ArrayList<>(state.admissions());
        sorted.sort(Comparator.comparingLong(AdmissionRecord::orderNo));
        long expected = 1;
        for (AdmissionRecord admission : sorted) {
            if (admission.orderNo() != expected) {
                issues.add(new ReconcileIssue("R9", "admission", String.valueOf(admission.studentId()),
                        "order_no 不连续，期望 " + expected + " 实际 " + admission.orderNo()));
            }
            expected++;
        }
    }
}
