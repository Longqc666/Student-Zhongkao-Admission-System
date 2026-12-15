package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Batch;
import com.zhongkao.admission.domain.Candidate;
import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.Plan;
import com.zhongkao.admission.domain.ReasonCode;
import com.zhongkao.admission.domain.Student;
import com.zhongkao.admission.domain.Volunteer;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * S1 场景回归测试。期望值来自 docs/testdata/S1_第二批隔离_预期结果.md v0.3；
 * 廖浩廷已逐项复核（21/21 一致）、何奕佳已独立复核，差异 0 处。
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
        assertThat(result.skipCount()).isEqualTo(2);
        assertThat(result.batch()).isEqualTo(2);
    }

    @Test
    void 第一志愿录取后不再给后续志愿记落选() {
        // 甲生 690 分低于 B 的控制线，乙生所在初中没有 B 的子计划。两人都先被 A 录取。
        List<Plan> plans = dataset.plans().stream().filter(plan -> plan.id() != 203).toList();
        Dataset noBForYi = new Dataset("no-b-for-yi", Fixtures.YEAR, "S1",
                dataset.highSchools(), dataset.juniorSchools(), dataset.students(), plans,
                dataset.qualifications(), dataset.volunteers());
        List<Candidate> candidates = List.of(
                candidate(dataset.student(100), 1, 2),
                candidate(dataset.student(103), 1, 2));
        BatchContext context = new BatchContext(2, candidates, new DatasetPlanResolver(noBForYi),
                Fixtures.state(noBForYi), Fixtures.PARAMS, Fixtures.YEAR);

        BatchResult result = new RankedBatchRunner().run(context);

        assertThat(result.admittedCount()).isEqualTo(2);
        assertThat(result.skipCount()).isZero();
        assertThat(context.state().skipLogs()).isEmpty();
        assertThat(context.state().admissions()).extracting(AdmissionRecord::planId)
                .containsExactly(200L, 201L);
    }

    @Test
    void 同梯度先按分数录取再记录未达线者当时的余额() {
        // 先传入 690 分的 C01，710 分的 C02 应先拿走 B 给甲初中的最后一个名额。
        Candidate lower = candidate(dataset.student(100), 2, 1);
        Candidate higher = candidate(dataset.student(101), 2);
        BatchResult result = new SecondBatchRunner().run(
                List.of(lower, higher), resolver, state, Fixtures.PARAMS, Fixtures.YEAR);

        assertThat(state.skipLogs()).containsExactly(
                new SkipLog(100, 2, 1, 202L, 2L, ReasonCode.BELOW_LINE, 0));
        assertThat(result.skipCount()).isEqualTo(1);
        assertThat(state.admissions()).extracting(AdmissionRecord::studentId).containsExactly(101L, 100L);
        assertThat(state.studentState(100).planId()).isEqualTo(200L);
    }

    @Test
    void 低于全市最低线整批跳过且不记录计划余额() {
        Student below = new Student(100, "C01", "甲生一", 10, 599, 3);
        Candidate candidate = candidate(below, 1, 2);
        BatchResult result = new SecondBatchRunner().run(
                List.of(candidate), resolver, state, Fixtures.PARAMS, Fixtures.YEAR);

        assertThat(result.skipCount()).isEqualTo(1);
        assertThat(state.skipLogs()).containsExactly(
                new SkipLog(100, 2, null, null, null, ReasonCode.BELOW_LINE, null));
        assertThat(state.admissions()).isEmpty();
        assertThat(state.balance(200).remain()).isEqualTo(1);
        assertThat(state.balance(202).remain()).isEqualTo(1);
    }

    private Candidate candidate(Student student, long... schools) {
        List<Volunteer> choices = new ArrayList<>();
        for (int i = 0; i < schools.length; i++) {
            choices.add(new Volunteer(Fixtures.YEAR, student.id(), 2, i + 1, schools[i]));
        }
        return new Candidate(student, Map.of(2, choices), Set.of(), Map.of());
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
        // 删除 A 给甲初中的子计划，C01 的第一志愿与 C02 的第二志愿都应记 NO_SUB_PLAN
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
