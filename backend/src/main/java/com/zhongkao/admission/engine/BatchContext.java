package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Candidate;
import com.zhongkao.admission.domain.RunParams;

import java.util.List;

public record BatchContext(
        int batch,
        List<Candidate> candidates,
        PlanResolver resolver,
        RunState state,
        RunParams params,
        int year
) {
}
