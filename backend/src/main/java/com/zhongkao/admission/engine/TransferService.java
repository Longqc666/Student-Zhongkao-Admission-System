package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.Plan;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 第一、二批余额转入同校第三批。流水按来源计划逐条，目标按高中汇总。
 * 先整体校验目标存在，再写，避免部分结转。
 */
public final class TransferService {
    public TransferResult transfer(Dataset dataset, RunState state, long runId, int sourceBatch) {
        if (sourceBatch != 1 && sourceBatch != 2) {
            throw new IllegalArgumentException("只支持第一、二批结转: " + sourceBatch);
        }
        Map<Long, Plan> targets = new HashMap<>();
        for (Plan plan : dataset.plans(3)) {
            targets.put(plan.schoolId(), plan);
        }

        List<Plan> sources = new ArrayList<>();
        for (Plan plan : dataset.plans(sourceBatch)) {
            if (state.balance(plan.id()).remain() > 0) {
                sources.add(plan);
            }
        }
        // 先整体校验，禁止部分结转
        for (Plan source : sources) {
            if (targets.get(source.schoolId()) == null) {
                throw new IllegalStateException(
                        "学校缺少第三批计划，无法结转: schoolId=" + source.schoolId() + ", source=" + source.code());
            }
        }

        int transferredSources = 0;
        int totalQty = 0;
        int skippedExisting = 0;
        for (Plan source : sources) {
            Plan target = targets.get(source.schoolId());
            if (state.hasTransfer(source.id(), target.id())) {
                skippedExisting++;
                continue;
            }
            int qty = state.balance(source.id()).remain();
            String key = "run:" + runId + ":plan:" + source.id() + "->" + target.id();
            state.transfer(source, target, qty, key);
            transferredSources++;
            totalQty += qty;
        }
        return new TransferResult(sourceBatch, transferredSources, totalQty, skippedExisting);
    }
}
