package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Candidate;
import com.zhongkao.admission.domain.Plan;
import com.zhongkao.admission.domain.ReasonCode;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 一次运行的可变内存状态。第 3 周由服务层在批次事务内加载、修改、持久化。
 */
public final class RunState implements AdmissionWriter {
    private final Map<Long, StudentAdmissionState> studentStates = new HashMap<>();
    private final Map<Long, PlanBalance> balances = new HashMap<>();
    private final List<AdmissionRecord> admissions = new ArrayList<>();
    private final List<SkipLog> skipLogs = new ArrayList<>();
    private final List<TransferRecord> transferRecords = new ArrayList<>();
    private final Set<String> transferKeys = new HashSet<>();
    private long nextOrderNo = 1;

    public RunState(Collection<Long> studentIds, Collection<Plan> plans) {
        for (Long studentId : studentIds) {
            studentStates.put(studentId, new StudentAdmissionState(studentId));
        }
        for (Plan plan : plans) {
            balances.put(plan.id(), new PlanBalance(plan.id(), plan.initialQuota()));
        }
    }

    public static RunState restore(Collection<Long> studentIds,
                                   Collection<Plan> plans,
                                   Collection<StudentAdmissionState> states,
                                   Collection<PlanBalance> restoredBalances,
                                   Collection<AdmissionRecord> restoredAdmissions,
                                   Collection<SkipLog> restoredSkipLogs,
                                   Collection<TransferRecord> restoredTransfers) {
        RunState state = new RunState(List.of(), List.of());
        for (Long studentId : studentIds) {
            state.studentStates.put(studentId, new StudentAdmissionState(studentId));
        }
        for (StudentAdmissionState restored : states) {
            state.studentStates.put(restored.studentId(), restored);
        }
        for (Plan plan : plans) {
            state.balances.put(plan.id(), new PlanBalance(plan.id(), plan.initialQuota(), 0, 0, 0, plan.initialQuota()));
        }
        for (PlanBalance restored : restoredBalances) {
            state.balances.put(restored.planId(), restored);
        }
        state.admissions.addAll(restoredAdmissions);
        state.skipLogs.addAll(restoredSkipLogs);
        for (TransferRecord transfer : restoredTransfers) {
            state.transferRecords.add(transfer);
            state.transferKeys.add(transfer.idempotencyKey());
        }
        long maxOrder = restoredAdmissions.stream().mapToLong(AdmissionRecord::orderNo).max().orElse(0);
        state.nextOrderNo = maxOrder + 1;
        return state;
    }

    public StudentAdmissionState studentState(long studentId) {
        StudentAdmissionState state = studentStates.get(studentId);
        if (state == null) {
            throw new IllegalArgumentException("未知考生: " + studentId);
        }
        return state;
    }

    public boolean isAdmitted(long studentId) {
        return studentState(studentId).admitted();
    }

    public PlanBalance balance(long planId) {
        PlanBalance balance = balances.get(planId);
        if (balance == null) {
            throw new IllegalArgumentException("未知计划: " + planId);
        }
        return balance;
    }

    /**
     * 用于从数据库恢复单个余额，或测试注入对账差异。调用方需保证余额等式成立。
     */
    public void replaceBalance(PlanBalance balance) {
        balances.put(balance.planId(), balance);
    }

    public Collection<PlanBalance> balances() {
        return balances.values();
    }

    public Collection<StudentAdmissionState> studentStates() {
        return studentStates.values();
    }

    public List<AdmissionRecord> admissions() {
        return List.copyOf(admissions);
    }

    public List<SkipLog> skipLogs() {
        return List.copyOf(skipLogs);
    }

    public List<AdmissionRecord> admissions(int batch) {
        return admissions.stream().filter(row -> row.batch() == batch).toList();
    }

    public void clearPersistedSkipLogs() {
        skipLogs.clear();
    }

    public List<TransferRecord> transferRecords() {
        return List.copyOf(transferRecords);
    }

    @Override
    public long admit(Candidate candidate, Plan plan, int seq) {
        StudentAdmissionState studentState = studentState(candidate.id());
        if (studentState.admitted()) {
            throw new IllegalStateException("考生重复录取: " + candidate.id());
        }
        PlanBalance balance = balance(plan.id());
        balance.admitOne();
        studentState.markAdmitted(plan.batch(), plan.schoolId(), plan.id());
        AdmissionRecord admission = new AdmissionRecord(
                candidate.id(), plan.id(), plan.batch(), seq,
                nextOrderNo++, candidate.score(), candidate.tieNo()
        );
        admissions.add(admission);
        return admission.orderNo();
    }

    public void skip(Candidate candidate, Plan plan, int seq, ReasonCode reasonCode, Integer remainBefore) {
        skipLogs.add(new SkipLog(
                candidate.id(), plan == null ? 0 : plan.batch(), seq,
                plan == null ? null : plan.id(),
                plan == null ? null : plan.schoolId(),
                reasonCode, remainBefore
        ));
    }

    public void skip(Candidate candidate, int batch, Integer seq, Long planId, Long schoolId,
                     ReasonCode reasonCode, Integer remainBefore) {
        skipLogs.add(new SkipLog(candidate.id(), batch, seq, planId, schoolId, reasonCode, remainBefore));
    }

    public void skipStudent(long studentId, int batch, ReasonCode reasonCode) {
        skipLogs.add(new SkipLog(studentId, batch, null, null, null, reasonCode, null));
    }

    public boolean hasTransfer(long sourcePlanId, long targetPlanId) {
        return transferKeys.contains(transferKey(sourcePlanId, targetPlanId));
    }

    public void transfer(Plan source, Plan target, int qty, String idempotencyKey) {
        String canonicalKey = transferKey(source.id(), target.id());
        if (transferKeys.contains(canonicalKey)) {
            return;
        }
        PlanBalance sourceBalance = balance(source.id());
        PlanBalance targetBalance = balance(target.id());
        sourceBalance.transferOut(qty);
        targetBalance.transferIn(qty);
        TransferRecord record = new TransferRecord(source.id(), target.id(), source.batch(), qty, idempotencyKey);
        transferRecords.add(record);
        transferKeys.add(canonicalKey);
    }

    public static String transferKey(long sourcePlanId, long targetPlanId) {
        return "run-plan:" + sourcePlanId + "->" + targetPlanId;
    }
}
