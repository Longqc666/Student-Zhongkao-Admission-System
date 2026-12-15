package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Batch;
import com.zhongkao.admission.domain.Candidate;
import com.zhongkao.admission.domain.Plan;
import com.zhongkao.admission.domain.ReasonCode;
import com.zhongkao.admission.domain.Volunteer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** 第二至第四批共用的梯度、志愿轮次和计划内排序。 */
public final class RankedBatchRunner implements BatchRunner {
    private static final Comparator<Candidate> PLAN_ORDER = Comparator
            .comparingInt(Candidate::score).reversed()
            .thenComparingInt(Candidate::tieNo)
            .thenComparingLong(Candidate::id);

    @Override
    public BatchResult run(BatchContext context) {
        Batch batch = Batch.of(context.batch());
        if (batch == Batch.FIRST) {
            throw new IllegalArgumentException("第一批按自主招生考核排名投档");
        }
        boolean quota = batch == Batch.SECOND;
        RunState state = context.state();
        int minimum = context.params().l();
        int skipped = 0;
        Map<Integer, Map<Integer, Map<Long, List<Choice>>>> rounds = new TreeMap<>();

        for (Candidate candidate : context.candidates()) {
            if (state.isAdmitted(candidate.id())) {
                continue;
            }
            int gradient = GradientLine.bucket(candidate.score(), context.params());
            if (!quota && gradient == 0) {
                state.skipStudent(candidate.id(), batch.code(), ReasonCode.BELOW_LINE);
                skipped++;
                continue;
            }
            for (Volunteer volunteer : candidate.volunteers(batch.code())) {
                if (volunteer.seq() > batch.volunteerLimit()) {
                    continue;
                }
                Plan plan = context.resolver().resolve(context.year(), volunteer.schoolId(),
                        batch.code(), candidate.juniorId());
                // 保留第二批原有的子计划和控制线日志口径。
                if (quota && plan == null) {
                    state.skip(candidate, batch.code(), volunteer.seq(), null, volunteer.schoolId(),
                            ReasonCode.NO_SUB_PLAN, null);
                    skipped++;
                    continue;
                }
                if (quota && candidate.score() < plan.threshold(minimum)) {
                    state.skip(candidate, plan, volunteer.seq(), ReasonCode.BELOW_LINE,
                            state.balance(plan.id()).remain());
                    skipped++;
                    continue;
                }
                rounds.computeIfAbsent(gradient, ignored -> new TreeMap<>())
                        .computeIfAbsent(volunteer.seq(), ignored -> new TreeMap<>())
                        .computeIfAbsent(plan == null ? Long.MIN_VALUE : plan.id(), ignored -> new ArrayList<>())
                        .add(new Choice(candidate, volunteer, plan));
            }
        }

        int admitted = 0;
        for (var byVolunteer : rounds.values()) {
            for (var byPlan : byVolunteer.entrySet()) {
                int seq = byPlan.getKey();
                for (List<Choice> choices : byPlan.getValue().values()) {
                    choices.sort(Comparator.comparing(Choice::candidate, PLAN_ORDER));
                    for (Choice choice : choices) {
                        Candidate candidate = choice.candidate();
                        if (state.isAdmitted(candidate.id())) {
                            continue;
                        }
                        Plan plan = choice.plan();
                        if (plan == null) {
                            state.skip(candidate, batch.code(), seq, null, choice.volunteer().schoolId(),
                                    ReasonCode.INVALID_CHOICE, null);
                            skipped++;
                        } else if (state.balance(plan.id()).remain() <= 0) {
                            state.skip(candidate, plan, seq, ReasonCode.QUOTA_FULL, 0);
                            skipped++;
                        } else {
                            state.admit(candidate, plan, seq);
                            admitted++;
                        }
                    }
                }
            }
        }
        return new BatchResult(batch.code(), admitted, skipped,
                context.resolver().plans(batch.code(), context.year()).size());
    }

    private record Choice(Candidate candidate, Volunteer volunteer, Plan plan) {
    }
}
