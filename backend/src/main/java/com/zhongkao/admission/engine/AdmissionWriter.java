package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Candidate;
import com.zhongkao.admission.domain.Plan;

/**
 * 录取写入契约。第 3 周由 RunState 在内存中实现，服务层在批次事务内统一持久化；
 * 第 5—6 周可替换为逐笔数据库写入实现，而不改批次运行器。
 */
public interface AdmissionWriter {
    long admit(Candidate candidate, Plan plan, int seq);
}
