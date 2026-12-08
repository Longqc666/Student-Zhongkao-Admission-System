package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Plan;

import java.util.List;

public interface PlanResolver {
    Plan resolve(long year, long schoolId, int batch, Long juniorId);

    List<Plan> plans(int batch, long year);
}
