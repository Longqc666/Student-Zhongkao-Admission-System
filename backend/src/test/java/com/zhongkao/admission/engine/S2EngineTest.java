package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Batch;
import com.zhongkao.admission.domain.Candidate;
import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.ReasonCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * S2 四批贯通场景（docs/testdata/S2_四批贯通_预期结果.md v0.1）。
 *
 * <p>当前覆盖第一至第四批与结转：#77 合并后第三、四批已有 RankedBatchRunner，
 * A6/A7/A8/A10/A14 断言已启用。
 *
 * <p>期望值来自推演文档，而该文档仍是 AI 辅助草稿，须何奕佳手工重推、第二人独立复核后才作为验收依据；
 * 本测试只作实现回归。
 */
class S2EngineTest {
    private final Dataset dataset = Fixtures.s2();

    private RunState runFirstAndSecond(RunState state) {
        PlanResolver resolver = new DatasetPlanResolver(dataset);
        List<Candidate> first = CandidateFactory.build(dataset, state, Batch.FIRST.code(), Fixtures.YEAR);
        new FirstBatchRunner().run(first, resolver, state, Fixtures.PARAMS, Fixtures.YEAR);
        List<Candidate> second = CandidateFactory.build(dataset, state, Batch.SECOND.code(), Fixtures.YEAR);
        new SecondBatchRunner().run(second, resolver, state, Fixtures.PARAMS, Fixtures.YEAR);
        return state;
    }

    @Test
    void A1_自招按考核排名而非总分() {
        RunState state = Fixtures.state(dataset);
        List<Candidate> candidates = CandidateFactory.build(dataset, state, Batch.FIRST.code(), Fixtures.YEAR);
        new FirstBatchRunner().run(candidates, new DatasetPlanResolver(dataset),
                state, Fixtures.PARAMS, Fixtures.YEAR);

        // C05（705，排名 1）录取；C03（718，排名 2）名额已满落选
        assertThat(state.isAdmitted(104)).isTrue();
        assertThat(state.isAdmitted(102)).isFalse();
        assertThat(state.admissions()).anySatisfy(a -> {
            assertThat(a.studentId()).isEqualTo(104);
            assertThat(a.batch()).isEqualTo(1);
            assertThat(a.seq()).isEqualTo(1);
            assertThat(a.planId()).isEqualTo(200);
        });
        assertThat(state.skipLogs().stream().filter(l -> l.studentId() == 102)
                .map(SkipLog::reasonCode)).contains(ReasonCode.QUOTA_FULL);
    }

    @Test
    void A2_无资格者第一批落选后仍可继续() {
        RunState state = Fixtures.state(dataset);
        List<Candidate> first = CandidateFactory.build(dataset, state, Batch.FIRST.code(), Fixtures.YEAR);
        new FirstBatchRunner().run(first, new DatasetPlanResolver(dataset),
                state, Fixtures.PARAMS, Fixtures.YEAR);

        // C01（735，无资格）第一批落选，原因 NO_QUALIFICATION
        assertThat(state.isAdmitted(100)).isFalse();
        assertThat(state.skipLogs().stream().filter(l -> l.studentId() == 100)
                .map(SkipLog::reasonCode)).contains(ReasonCode.NO_QUALIFICATION);

        List<Candidate> second = CandidateFactory.build(dataset, state, Batch.SECOND.code(), Fixtures.YEAR);
        new SecondBatchRunner().run(second, new DatasetPlanResolver(dataset),
                state, Fixtures.PARAMS, Fixtures.YEAR);

        // 同一人在第二批被录取，说明落选者没有被前批排除
        assertThat(state.isAdmitted(100)).isTrue();
        assertThat(state.studentState(100).batch()).isEqualTo(2);
    }

    @Test
    void A3_A4_同分序号决定最后一个余额() {
        RunState state = runFirstAndSecond(Fixtures.state(dataset));

        // C07（690、序号 1）与 C08（690、序号 2）同报 P-H01-2-J1，只剩 1 个余额
        assertThat(state.admissions().stream()
                .filter(a -> a.planId() == 201)
                .map(AdmissionRecord::studentId)
                .toList()).containsExactlyInAnyOrder(100L, 102L, 106L);
        assertThat(state.isAdmitted(107)).isFalse();
        assertThat(state.skipLogs().stream().filter(l -> l.studentId() == 107)
                .map(SkipLog::reasonCode)).contains(ReasonCode.QUOTA_FULL);
    }

    @Test
    void A5_前两批无余额可结转() {
        RunState state = runFirstAndSecond(Fixtures.state(dataset));

        assertThat(state.balance(201).remain()).isZero();
        assertThat(state.balance(202).remain()).isZero();
        assertThat(state.balance(204).remain()).isZero();
        assertThat(state.balance(200).remain()).isZero();

        TransferService transferService = new TransferService();
        assertThat(transferService.transfer(dataset, state, 1L, 1).transferredSources()).isZero();
        assertThat(transferService.transfer(dataset, state, 1L, 2).transferredSources()).isZero();
        assertThat(state.transferRecords()).isEmpty();
        // 第三批仍是初始名额
        assertThat(state.balance(203).remain()).isEqualTo(4);
        assertThat(state.balance(205).remain()).isEqualTo(1);
    }

    @Test
    void A9_边界分数() {
        RunState state = runFirstAndSecond(Fixtures.state(dataset));

        // C13 恰等于名额控制线 660，可以投档但因名额满落选，原因不能是 BELOW_LINE
        assertThat(state.skipLogs().stream().filter(l -> l.studentId() == 112)
                .map(SkipLog::reasonCode)).contains(ReasonCode.QUOTA_FULL);
        // C14 645 < 660，低于门槛
        assertThat(state.skipLogs().stream().filter(l -> l.studentId() == 113)
                .map(SkipLog::reasonCode)).contains(ReasonCode.BELOW_LINE);
        // C16 恰等于全市线 600，可投档但低于 660 的子计划门槛
        assertThat(state.skipLogs().stream().filter(l -> l.studentId() == 115)
                .map(SkipLog::reasonCode)).contains(ReasonCode.BELOW_LINE);
        // C17 599 < 600：不消耗任何余额、不产生录取，但实现会记一条 BELOW_LINE 作为未录取原因；
        // TD-S2-02 的 A9 原写"从未进入投档"，口径需改为"不消耗余额 + 记录 BELOW_LINE"，已记入 3.7 差异记录。
        assertThat(state.isAdmitted(116)).isFalse();
        assertThat(state.skipLogs().stream().filter(l -> l.studentId() == 116)
                .map(SkipLog::reasonCode)).contains(ReasonCode.BELOW_LINE);
        assertThat(state.balance(202).admitted()).isEqualTo(2);
    }

    @Test
    void A11_A12_前两批录取数与跨批排除() {
        RunState state = runFirstAndSecond(Fixtures.state(dataset));

        // 一批 1 人 + 二批 6 人
        assertThat(state.admissions()).hasSize(7);
        assertThat(state.admissions()).extracting(AdmissionRecord::studentId)
                .containsExactlyInAnyOrder(104L, 100L, 102L, 106L, 101L, 103L, 109L);

        // C05 已在第一批录取，不再出现在第二批候选里
        List<Candidate> second = CandidateFactory.build(dataset, state, Batch.SECOND.code(), Fixtures.YEAR);
        assertThat(second).extracting(Candidate::id).doesNotContain(104L);
    }

    @Test
    void A13_计划不超额且余额等式成立() {
        RunState state = runFirstAndSecond(Fixtures.state(dataset));

        assertThat(state.balance(200).admitted()).isEqualTo(1);
        assertThat(state.balance(201).admitted()).isEqualTo(3);
        assertThat(state.balance(202).admitted()).isEqualTo(2);
        assertThat(state.balance(204).admitted()).isEqualTo(1);
        state.balances().forEach(PlanBalance::verify);
    }

    @Test
    void A6到A10_第三批与第四批() {
        RunState state = runFirstAndSecond(Fixtures.state(dataset));
        PlanResolver resolver = new DatasetPlanResolver(dataset);
        for (int batch : new int[]{3, 4}) {
            List<Candidate> candidates = CandidateFactory.build(dataset, state, batch, Fixtures.YEAR);
            new RankedBatchRunner().run(new BatchContext(batch, candidates, resolver, state,
                    Fixtures.PARAMS, Fixtures.YEAR));
        }

        // A6：P-H01-3 录取顺序 C08 → C13 → C14 → C11（690/660/645/675）
        List<AdmissionRecord> h01 = state.admissions().stream()
                .filter(a -> a.planId() == 203).toList();
        assertThat(h01).extracting(AdmissionRecord::studentId)
                .containsExactly(107L, 112L, 113L, 110L);

        // A7：最低录取分 645，末位考生却是 C11（675、志愿 2），二者不是同一个人
        assertThat(h01.stream().mapToInt(AdmissionRecord::score).min().orElseThrow()).isEqualTo(645);
        AdmissionRecord last = h01.get(h01.size() - 1);
        assertThat(last.studentId()).isEqualTo(110L);
        assertThat(last.score()).isEqualTo(675);
        assertThat(last.seq()).isEqualTo(2);

        // A8：C15（638、第 4 梯度、志愿 1）第三批落选于 H-01；C11（675、第 3 梯度、志愿 2）录取
        assertThat(state.skipLogs().stream()
                .filter(l -> l.studentId() == 114 && l.batch() == 3)
                .map(SkipLog::reasonCode)).contains(ReasonCode.QUOTA_FULL);

        // A10：H-04 零录取、余额 2
        assertThat(state.balance(207).admitted()).isZero();
        assertThat(state.balance(207).remain()).isEqualTo(2);

        // 第四批：H-03 录取 C09、C12、C15
        assertThat(state.admissions().stream().filter(a -> a.planId() == 206)
                .map(AdmissionRecord::studentId).toList())
                .containsExactly(108L, 111L, 114L);

        // A11：全批录取 15 人，未录取只有 C16（600）、C17（599）
        assertThat(state.admissions()).hasSize(15);
        assertThat(state.studentStates().stream().filter(s -> !s.admitted())
                .map(StudentAdmissionState::studentId))
                .containsExactlyInAnyOrder(115L, 116L);
        state.balances().forEach(PlanBalance::verify);
    }

    @Test
    void belowCityLineLogsAreBatchLevelInAllRankedBatches() {
        RunState state = runFirstAndSecond(Fixtures.state(dataset));
        PlanResolver resolver = new DatasetPlanResolver(dataset);
        for (int batch : new int[]{3, 4}) {
            List<Candidate> candidates = CandidateFactory.build(dataset, state, batch, Fixtures.YEAR);
            new RankedBatchRunner().run(new BatchContext(batch, candidates, resolver, state,
                    Fixtures.PARAMS, Fixtures.YEAR));
        }

        // #84: C17 (599 < L=600) is filtered before any plan or volunteer is processed.
        List<SkipLog> logs = state.skipLogs().stream()
                .filter(log -> log.studentId() == 116L && log.batch() >= 2)
                .toList();
        assertThat(logs).extracting(SkipLog::batch).containsExactly(2, 3, 4);
        assertThat(logs).allSatisfy(log -> {
            assertThat(log.reasonCode()).isEqualTo(ReasonCode.BELOW_LINE);
            assertThat(log.seq()).isNull();
            assertThat(log.planId()).isNull();
            assertThat(log.schoolId()).isNull();
            assertThat(log.remainBefore()).isNull();
        });
        assertThat(state.isAdmitted(116L)).isFalse();
        assertThat(state.admissions()).hasSize(15);
        state.balances().forEach(PlanBalance::verify);
    }
}
