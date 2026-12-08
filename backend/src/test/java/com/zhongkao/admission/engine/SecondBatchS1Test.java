package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Batch;
import com.zhongkao.admission.domain.Candidate;
import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.Plan;
import com.zhongkao.admission.domain.ReasonCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * S1 场景回归测试。期望值来自 docs/testdata/S1_第二批隔离_预期结果.md v0.2；
 * 该文件是 AI 辅助草稿，尚未完成廖浩廷手工重推与何奕佳独立复核，
 * 因此本测试只作实现回归，不作为 G3 人工预期验收证据。
 */
class SecondBatchS1Test {
    private final Dataset dataset = Fixtures.s1();
    private final RunState state = Fixtures.state(dataset);
    private final PlanResolver resolver = new DatasetPlanResolver(dataset);

    @Test
    void S1_A1到A9_与推演草稿对齐() {
        List<Candidate> candidates = CandidateFactory.build(dataset, state, Batch.SECOND.code(), Fixtures.YEAR);
        BatchResult result = new SecondBatchRunner().run(
                candidates, resolver, state, Fixtures.PARAMS, Fixtures.YEAR);

        // A1：C02（710）未录取
        assertThat(state.isAdmitted(101)).isFalse();
        // A2：C01（690）录取且志愿序号 1
        assertThat(state.isAdmitted(100)).isTrue();
        assertThat(state.admissions()).anySatisfy(a -> {
            assertThat(a.studentId()).isEqualTo(100);
            assertThat(a.seq()).isEqualTo(1);
            assertThat(a.planId()).isEqualTo(200);
        });
        // A3：C04（705）录取
        assertThat(state.isAdmitted(103)).isTrue();
        // A4/A6：P-A-乙 余额 1；P-A-甲 余额 0、已录 1
        assertThat(state.balance(201).remain()).isEqualTo(1);
        assertThat(state.balance(200).remain()).isZero();
        assertThat(state.balance(200).admitted()).isEqualTo(1);
        // A5：A 中学本批名单 = {C01,C04,C05}
        assertThat(state.admissions().stream()
                .filter(a -> a.planId() == 200 || a.planId() == 201)
                .map(AdmissionRecord::studentId)
                .toList()).containsExactlyInAnyOrder(100L, 103L, 104L);
        // 第二志愿 C02 的记录应为 QUOTA_FULL，而非 NO_SUB_PLAN
        assertThat(state.skipLogs().stream()
                .filter(log -> log.studentId() == 101 && log.seq() != null && log.seq() == 2)
                .map(SkipLog::reasonCode)).contains(ReasonCode.QUOTA_FULL);
        assertThat(result.admittedCount()).isEqualTo(4);
        assertThat(result.batch()).isEqualTo(2);
    }

    @Test
    void 结转按子计划逐条并幂等() {
        List<Candidate> candidates = CandidateFactory.build(dataset, state, Batch.SECOND.code(), Fixtures.YEAR);
        new SecondBatchRunner().run(candidates, resolver, state, Fixtures.PARAMS, Fixtures.YEAR);
        TransferService transferService = new TransferService();

        TransferResult first = transferService.transfer(dataset, state, 1L, 2);
        assertThat(first.transferredSources()).isEqualTo(2);
        assertThat(first.totalQty()).isEqualTo(2);
        assertThat(state.transferRecords()).hasSize(2);
        assertThat(state.transferRecords()).extracting(TransferRecord::sourcePlanId)
                .containsExactlyInAnyOrder(201L, 203L);

        // A8：第三批有效名额 A=5、B=3
        assertThat(state.balance(210).transferIn()).isEqualTo(1);
        assertThat(state.balance(210).remain()).isEqualTo(5);
        assertThat(state.balance(211).transferIn()).isEqualTo(1);
        assertThat(state.balance(211).remain()).isEqualTo(3);

        // A9：重复执行不增额
        TransferResult second = transferService.transfer(dataset, state, 1L, 2);
        assertThat(second.totalQty()).isZero();
        assertThat(state.transferRecords()).hasSize(2);
        assertThat(state.balance(210).remain()).isEqualTo(5);
        assertThat(state.balance(211).remain()).isEqualTo(3);
        state.balances().forEach(PlanBalance::verify);
    }

    @Test
    void 无子计划记NO_SUB_PLAN而不是名额满() {
        Dataset dataset = Fixtures.s1();
        // 删除 A 给甲初中的子计划，C01 与 C02 的第二志愿都应记 NO_SUB_PLAN
        List<Plan> plans = dataset.plans().stream().filter(p -> p.id() != 200).toList();
        Dataset withoutSubPlan = new Dataset("s1-without-subplan", Fixtures.YEAR, "S1",
                dataset.highSchools(), dataset.juniorSchools(), dataset.students(), plans,
                dataset.qualifications(), dataset.volunteers());
        RunState state = Fixtures.state(withoutSubPlan);
        List<Candidate> candidates = CandidateFactory.build(withoutSubPlan, state, Batch.SECOND.code(), Fixtures.YEAR);
        new SecondBatchRunner().run(candidates, new DatasetPlanResolver(withoutSubPlan),
                state, Fixtures.PARAMS, Fixtures.YEAR);

        assertThat(state.skipLogs().stream()
                .filter(log -> log.studentId() == 100)
                .map(SkipLog::reasonCode)).contains(ReasonCode.NO_SUB_PLAN);
        assertThat(state.admissions()).extracting(AdmissionRecord::studentId)
                .doesNotContain(100L);
    }
}
