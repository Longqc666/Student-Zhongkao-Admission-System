package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Batch;
import com.zhongkao.admission.domain.Candidate;
import com.zhongkao.admission.domain.RunParams;

import java.util.List;

public final class SecondBatchRunner implements BatchRunner {
    @Override
    public BatchResult run(BatchContext context) {
        return run(context.candidates(), context.resolver(), context.state(), context.params(), context.year());
    }

    public BatchResult run(List<Candidate> candidates, PlanResolver resolver, RunState state,
                           RunParams params, int year) {
        return new RankedBatchRunner().run(
                new BatchContext(Batch.SECOND.code(), candidates, resolver, state, params, year));
    }
}
