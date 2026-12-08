package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Batch;
import com.zhongkao.admission.domain.Dataset;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReconcileServiceTest {
    @Test
    void 完成第二批并结转后对账为0() {
        Dataset dataset = Fixtures.s1();
        RunState state = Fixtures.state(dataset);
        var candidates = CandidateFactory.build(dataset, state, Batch.SECOND.code(), Fixtures.YEAR);
        new SecondBatchRunner().run(candidates, new DatasetPlanResolver(dataset),
                state, Fixtures.PARAMS, Fixtures.YEAR);
        new TransferService().transfer(dataset, state, 1L, 2);

        ReconcileResult result = new ReconcileService().reconcile(dataset, state);
        assertThat(result.issues()).isEmpty();
        assertThat(result.issueCount()).isZero();
    }

    @Test
    void 目标转入没有流水时报告R7() {
        Dataset dataset = Fixtures.s1();
        RunState state = Fixtures.state(dataset);
        state.balance(210).transferIn(1); // 人为制造“目标转入 1，但无流水”

        ReconcileResult result = new ReconcileService().reconcile(dataset, state);
        assertThat(result.issues()).anySatisfy(issue -> {
            assertThat(issue.code()).isEqualTo("R7");
            assertThat(issue.entityId()).isEqualTo("210");
        });
    }

    @Test
    void 录取明细与余额不一致时报告R2() {
        Dataset dataset = Fixtures.s1();
        RunState state = Fixtures.state(dataset);
        var candidates = CandidateFactory.build(dataset, state, Batch.SECOND.code(), Fixtures.YEAR);
        new SecondBatchRunner().run(candidates, new DatasetPlanResolver(dataset),
                state, Fixtures.PARAMS, Fixtures.YEAR);
        // 人为把 P-A-甲 的已录数改为 2（转入 1 使等式仍成立），但明细只有 1 条
        state.replaceBalance(new PlanBalance(200, 1, 1, 0, 2, 0));

        ReconcileResult result = new ReconcileService().reconcile(dataset, state);
        assertThat(result.issues()).anySatisfy(issue -> {
            assertThat(issue.code()).isEqualTo("R2");
            assertThat(issue.entityId()).isEqualTo("P-A-甲");
        });
    }
}
