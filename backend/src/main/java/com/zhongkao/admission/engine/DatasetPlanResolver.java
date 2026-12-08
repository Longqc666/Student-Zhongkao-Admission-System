package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.Plan;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 基于 Dataset 的计划解析器。键为 (year, schoolId, batch, juniorKey)，
 * 第二批 juniorKey = juniorId；其他批次 juniorKey = 0。
 */
public final class DatasetPlanResolver implements PlanResolver {
    private final Dataset dataset;
    private final Map<String, Plan> index = new HashMap<>();

    public DatasetPlanResolver(Dataset dataset) {
        this.dataset = dataset;
        for (Plan plan : dataset.plans()) {
            index.put(key(plan.year(), plan.schoolId(), plan.batch(), plan.juniorId()), plan);
        }
    }

    private static String key(long year, long schoolId, int batch, Long juniorId) {
        return year + ":" + schoolId + ":" + batch + ":" + (juniorId == null ? 0 : juniorId);
    }

    @Override
    public Plan resolve(long year, long schoolId, int batch, Long juniorId) {
        Long juniorKey = batch == 2 ? juniorId : null;
        return index.get(key(year, schoolId, batch, juniorKey));
    }

    @Override
    public List<Plan> plans(int batch, long year) {
        List<Plan> result = new ArrayList<>();
        for (Plan plan : dataset.plans(batch)) {
            if (plan.year() == year) {
                result.add(plan);
            }
        }
        result.sort(Comparator.comparingLong(Plan::id));
        return result;
    }
}
