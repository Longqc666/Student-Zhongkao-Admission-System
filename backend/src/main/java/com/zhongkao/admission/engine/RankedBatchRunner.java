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
    private static final Comparator<Candidate> SAME_SCORE_ORDER = Comparator
            .comparingInt(Candidate::tieNo)
            .thenComparingLong(Candidate::id);

    @Override
    public BatchResult run(BatchContext context) {
        Batch batch = Batch.of(context.batch());
        if (batch == Batch.FIRST) {
            throw new IllegalArgumentException("第一批按自主招生考核排名投档");
        }
        RunState state = context.state();
        int skipped = 0;
        // 按梯度、志愿序号、计划 ID 依次分组。分组时还不知道前一志愿能否录取。
        Map<Integer, Map<Integer, Map<Long, List<Choice>>>> rounds = new TreeMap<>();

        // 每个考生只参加一次分数桶内排序，各志愿继承这份顺序。
        Map<Integer, List<Candidate>> byScore = new TreeMap<>(Comparator.reverseOrder());
        for (Candidate candidate : context.candidates()) {
            if (state.isAdmitted(candidate.id())) {
                continue;
            }
            if (candidate.score() < context.params().l()) {
                state.skipStudent(candidate.id(), batch.code(), ReasonCode.BELOW_LINE);
                skipped++;
                continue;
            }
            byScore.computeIfAbsent(candidate.score(), ignored -> new ArrayList<>()).add(candidate);
        }

        for (List<Candidate> sameScore : byScore.values()) {
            sameScore.sort(SAME_SCORE_ORDER);
            int gradient = GradientLine.bucket(sameScore.getFirst().score(), context.params());
            var bySeq = rounds.computeIfAbsent(gradient, ignored -> new TreeMap<>());
            for (Candidate candidate : sameScore) {
                for (Volunteer volunteer : candidate.volunteers(batch.code())) {
                    if (volunteer.seq() > batch.volunteerLimit()) {
                        continue;
                    }
                    Plan plan = context.resolver().resolve(context.year(), volunteer.schoolId(),
                            batch.code(), candidate.juniorId());
                    long planKey = plan == null ? Long.MIN_VALUE : plan.id();
                    var byPlan = bySeq.computeIfAbsent(volunteer.seq(), ignored -> new TreeMap<>());
                    byPlan.computeIfAbsent(planKey, ignored -> new ArrayList<>())
                            .add(new Choice(candidate, volunteer, plan));
                }
            }
        }

        int admitted = 0;
        for (var bySeq : rounds.values()) {
            for (var byPlan : bySeq.values()) {
                for (List<Choice> choices : byPlan.values()) {
                    for (Choice choice : choices) {
                        // 靠前的志愿已录取，后面的志愿无需再查余额或记录落选。
                        if (state.isAdmitted(choice.candidate().id())) {
                            continue;
                        }
                        if (tryAdmit(context, choice)) {
                            admitted++;
                        } else {
                            skipped++;
                        }
                    }
                }
            }
        }
        return new BatchResult(batch.code(), admitted, skipped,
                context.resolver().plans(batch.code(), context.year()).size());
    }

    /** 轮到这条志愿时，先判资格再判余额。成功扣一个名额，失败记录一次原因。 */
    private boolean tryAdmit(BatchContext context, Choice choice) {
        RunState state = context.state();
        boolean secondBatch = context.batch() == Batch.SECOND.code();
        Candidate candidate = choice.candidate();
        Plan plan = choice.plan();
        int seq = choice.volunteer().seq();
        if (plan == null) {
            ReasonCode reason = secondBatch ? ReasonCode.NO_SUB_PLAN : ReasonCode.INVALID_CHOICE;
            state.skip(candidate, context.batch(), seq, null, choice.volunteer().schoolId(), reason, null);
            return false;
        }

        int remaining = state.balance(plan.id()).remain();
        if (secondBatch && candidate.score() < plan.threshold(context.params().l())) {
            state.skip(candidate, plan, seq, ReasonCode.BELOW_LINE, remaining);
            return false;
        }
        if (remaining <= 0) {
            state.skip(candidate, plan, seq, ReasonCode.QUOTA_FULL, 0);
            return false;
        }
        state.admit(candidate, plan, seq);
        return true;
    }

    private record Choice(Candidate candidate, Volunteer volunteer, Plan plan) {
    }
}
