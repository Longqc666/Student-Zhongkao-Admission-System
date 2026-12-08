package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Batch;
import com.zhongkao.admission.domain.Candidate;
import com.zhongkao.admission.domain.Plan;
import com.zhongkao.admission.domain.ReasonCode;
import com.zhongkao.admission.domain.RunParams;
import com.zhongkao.admission.domain.Volunteer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 第二至第四批统招骨架。第二批通过 juniorId 解析子计划；
 * 第三、四批只需换 resolver 与门槛函数。
 */
public final class SecondBatchRunner implements BatchRunner {
    @Override
    public BatchResult run(BatchContext context) {
        return run(context.candidates(), context.resolver(), context.state(), context.params(), context.year());
    }

    public BatchResult run(List<Candidate> candidates, PlanResolver resolver, RunState state,
                           RunParams params, int year) {
        int batch = Batch.SECOND.code();
        int maxVolunteer = Batch.SECOND.volunteerLimit();
        int maxGradient = GradientLine.maxBucket(params);
        List<Plan> plans = resolver.plans(batch, year)
                .stream()
                .sorted(Comparator.comparingLong(Plan::id))
                .toList();

        // gradient -> seq -> planId -> candidates
        Map<Integer, Map<Integer, Map<Long, List<Candidate>>>> index = new HashMap<>();
        int skipped = 0;
        for (Candidate candidate : candidates) {
            for (Volunteer volunteer : candidate.volunteers(batch)) {
                if (volunteer.seq() > maxVolunteer) {
                    continue;
                }
                Plan plan = resolver.resolve(year, volunteer.schoolId(), batch, candidate.juniorId());
                if (plan == null) {
                    state.skip(candidate, batch, volunteer.seq(), null, volunteer.schoolId(),
                            ReasonCode.NO_SUB_PLAN, null);
                    skipped++;
                    continue;
                }
                if (candidate.score() < plan.threshold(params.l())) {
                    state.skip(candidate, batch, volunteer.seq(), plan.id(), plan.schoolId(),
                            ReasonCode.BELOW_LINE, state.balance(plan.id()).remain());
                    skipped++;
                    continue;
                }
                int gradient = GradientLine.bucket(candidate.score(), params);
                if (gradient == 0) {
                    state.skip(candidate, batch, volunteer.seq(), plan.id(), plan.schoolId(),
                            ReasonCode.BELOW_LINE, state.balance(plan.id()).remain());
                    skipped++;
                    continue;
                }
                index.computeIfAbsent(gradient, key -> new HashMap<>())
                        .computeIfAbsent(volunteer.seq(), key -> new HashMap<>())
                        .computeIfAbsent(plan.id(), key -> new ArrayList<>())
                        .add(candidate);
            }
        }

        int admitted = 0;
        for (int gradient = 1; gradient <= maxGradient; gradient++) {
            Map<Integer, Map<Long, List<Candidate>>> bySeq = index.get(gradient);
            if (bySeq == null) {
                continue;
            }
            for (int seq = 1; seq <= maxVolunteer; seq++) {
                Map<Long, List<Candidate>> byPlan = bySeq.get(seq);
                if (byPlan == null) {
                    continue;
                }
                for (Plan plan : plans) {
                    List<Candidate> bucket = byPlan.get(plan.id());
                    if (bucket == null || bucket.isEmpty()) {
                        continue;
                    }
                    bucket.sort(Comparator
                            .comparingInt(Candidate::score).reversed()
                            .thenComparingInt(Candidate::tieNo)
                            .thenComparingLong(Candidate::id));
                    for (Candidate candidate : bucket) {
                        if (state.isAdmitted(candidate.id())) {
                            continue;
                        }
                        PlanBalance balance = state.balance(plan.id());
                        if (balance.remain() <= 0) {
                            state.skip(candidate, batch, seq, plan.id(), plan.schoolId(),
                                    ReasonCode.QUOTA_FULL, 0);
                            skipped++;
                            continue;
                        }
                        state.admit(candidate, plan, seq);
                        admitted++;
                    }
                }
            }
        }
        return new BatchResult(batch, admitted, skipped, plans.size());
    }
}
