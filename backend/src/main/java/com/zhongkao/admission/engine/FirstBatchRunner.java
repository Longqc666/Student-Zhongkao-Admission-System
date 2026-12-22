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
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class FirstBatchRunner implements BatchRunner {
    @Override
    public BatchResult run(BatchContext context) {
        return run(context.candidates(), context.resolver(), context.state(), context.params(), context.year());
    }

    public BatchResult run(List<Candidate> candidates, PlanResolver resolver, RunState state,
                           RunParams params, int year) {
        List<Plan> plans = resolver.plans(Batch.FIRST.code(), year)
                .stream()
                .sorted(Comparator.comparingLong(Plan::id))
                .toList();
        Set<Long> logged = new HashSet<>();
        int admitted = 0;
        int skipped = 0;

        Map<Long, List<Candidate>> candidatesBySchool = new HashMap<>();
        for (Candidate candidate : candidates) {
            Volunteer volunteer = candidate.volunteer(Batch.FIRST.code(), 1);
            if (volunteer != null) {
                candidatesBySchool.computeIfAbsent(volunteer.schoolId(), ignored -> new ArrayList<>())
                        .add(candidate);
            }
        }
        for (Plan plan : plans) {
            int threshold = plan.threshold(params.l());
            List<Candidate> bucket = new ArrayList<>();
            for (Candidate candidate : candidatesBySchool.getOrDefault(plan.schoolId(), List.of())) {
                if (!candidate.qualified(plan.schoolId())) {
                    state.skip(candidate, Batch.FIRST.code(), 1, plan.id(), plan.schoolId(),
                            ReasonCode.NO_QUALIFICATION, state.balance(plan.id()).remain());
                    logged.add(candidate.id());
                    skipped++;
                } else if (candidate.score() < threshold) {
                    state.skip(candidate, Batch.FIRST.code(), 1, plan.id(), plan.schoolId(),
                            ReasonCode.BELOW_LINE, state.balance(plan.id()).remain());
                    logged.add(candidate.id());
                    skipped++;
                } else {
                    bucket.add(candidate);
                }
            }
            bucket.sort(Comparator
                    .comparingInt((Candidate c) -> c.examRank(plan.schoolId()))
                    .thenComparingLong(Candidate::id));
            for (Candidate candidate : bucket) {
                PlanBalance balance = state.balance(plan.id());
                if (balance.remain() <= 0) {
                    state.skip(candidate, Batch.FIRST.code(), 1, plan.id(), plan.schoolId(),
                            ReasonCode.QUOTA_FULL, 0);
                    logged.add(candidate.id());
                    skipped++;
                    continue;
                }
                state.admit(candidate, plan, 1);
                admitted++;
            }
        }

        for (Candidate candidate : candidates) {
            if (state.isAdmitted(candidate.id()) || logged.contains(candidate.id())) {
                continue;
            }
            Volunteer volunteer = candidate.volunteer(Batch.FIRST.code(), 1);
            if (volunteer == null) {
                continue;
            }
            Plan plan = resolver.resolve(year, volunteer.schoolId(), Batch.FIRST.code(), null);
            if (plan == null) {
                state.skip(candidate, Batch.FIRST.code(), 1, null, volunteer.schoolId(),
                        ReasonCode.INVALID_CHOICE, null);
                skipped++;
            }
        }
        return new BatchResult(Batch.FIRST.code(), admitted, skipped, plans.size());
    }
}
