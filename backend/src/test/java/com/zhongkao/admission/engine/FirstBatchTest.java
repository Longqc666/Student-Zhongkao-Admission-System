package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Batch;
import com.zhongkao.admission.domain.Candidate;
import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.ReasonCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class FirstBatchTest {
    private final Dataset dataset = Fixtures.firstBatch();
    private final RunState state = Fixtures.state(dataset);

    @Test
    void 按考核排名录取_资格与控制线分别拦截() {
        List<Candidate> candidates = CandidateFactory.build(dataset, state, Batch.FIRST.code(), Fixtures.YEAR);
        BatchResult result = new FirstBatchRunner().run(
                candidates, new DatasetPlanResolver(dataset), state, Fixtures.PARAMS, Fixtures.YEAR);

        // 排名 1 的 S2 先录；计划 1 个名额，排名 2/4 落选
        assertThat(state.isAdmitted(101)).isTrue();
        assertThat(state.admissions()).anySatisfy(a -> {
            assertThat(a.studentId()).isEqualTo(101);
            assertThat(a.batch()).isEqualTo(1);
            assertThat(a.seq()).isEqualTo(1);
        });
        assertThat(state.isAdmitted(100)).isFalse();
        assertThat(state.isAdmitted(104)).isFalse();
        // 未获资格 -> NOT_QUALIFIED；低于控制线 -> BELOW_LINE
        assertThat(state.skipLogs().stream().filter(l -> l.studentId() == 102)
                .map(SkipLog::reasonCode)).contains(ReasonCode.NO_QUALIFICATION);
        assertThat(state.skipLogs().stream().filter(l -> l.studentId() == 103)
                .map(SkipLog::reasonCode)).contains(ReasonCode.BELOW_LINE);
        assertThat(result.admittedCount()).isEqualTo(1);
    }

    @Test
    void 前批录取者不进入后批候选() {
        List<Candidate> first = CandidateFactory.build(dataset, state, Batch.FIRST.code(), Fixtures.YEAR);
        new FirstBatchRunner().run(first, new DatasetPlanResolver(dataset), state, Fixtures.PARAMS, Fixtures.YEAR);

        List<Candidate> second = CandidateFactory.build(dataset, state, Batch.SECOND.code(), Fixtures.YEAR);
        assertThat(second).extracting(Candidate::id).doesNotContain(101L);
    }
}
