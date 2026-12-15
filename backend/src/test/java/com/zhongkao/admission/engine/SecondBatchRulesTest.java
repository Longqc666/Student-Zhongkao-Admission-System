package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Batch;
import com.zhongkao.admission.domain.Candidate;
import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.HighSchool;
import com.zhongkao.admission.domain.JuniorSchool;
import com.zhongkao.admission.domain.Plan;
import com.zhongkao.admission.domain.PlanCategory;
import com.zhongkao.admission.domain.ReasonCode;
import com.zhongkao.admission.domain.Student;
import com.zhongkao.admission.domain.Volunteer;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 第二批补充回归：隔离正面反证、同分序号、控制线边界、不足额与空结果、前批已录排除、一人至多一条录取。
 *
 * <p>期望值均为按任务书与决策记录手工推导后再由本测试校核的规则结论，
 * 不取自系统输出。S1 基准见 docs/testdata/S1_第二批隔离_预期结果.md v0.3。</p>
 */
class SecondBatchRulesTest {
    private static final long JUNIOR = 10L;
    private static final long SCHOOL = 1L;

    @Test
    void 隔离_落选者不能借其他初中的余额() {
        Executed executed = execute(Fixtures.s1());
        RunState state = executed.state();

        // C02（101，甲初中）落选，但 P-A-乙（201）还剩 1 个名额
        assertThat(state.isAdmitted(101)).isFalse();
        assertThat(state.balance(201).remain()).isEqualTo(1);
        assertThat(state.balance(201).admitted()).isEqualTo(2);

        // 201 计划录取的只能是乙初中考生（103、104）
        assertThat(state.admissions().stream()
                .filter(admission -> admission.planId() == 201)
                .map(AdmissionRecord::studentId)
                .toList()).containsExactlyInAnyOrder(103L, 104L);

        // C02 的两次落选原因都是名额已满，不是无子计划或低于控制线
        assertThat(state.skipLogs().stream()
                .filter(log -> log.studentId() == 101)
                .map(SkipLog::reasonCode)
                .toList()).containsExactly(ReasonCode.QUOTA_FULL, ReasonCode.QUOTA_FULL);
    }

    @Test
    void 同分按同分序号升序_序号小者先录() {
        Student lowerTieNo = student(100, 700, 5);
        Student higherTieNo = student(101, 700, 2);
        Dataset dataset = dataset(
                List.of(lowerTieNo, higherTieNo),
                List.of(quotaPlan(200, 1, 600)),
                List.of(volunteer(100), volunteer(101))
        );

        Executed executed = execute(dataset);

        assertThat(executed.state().isAdmitted(101)).isTrue();
        assertThat(executed.state().isAdmitted(100)).isFalse();
        assertThat(executed.result().admittedCount()).isEqualTo(1);
        assertThat(executed.state().skipLogs()).anySatisfy(log -> {
            assertThat(log.studentId()).isEqualTo(100);
            assertThat(log.reasonCode()).isEqualTo(ReasonCode.QUOTA_FULL);
        });
    }

    @Test
    void 控制线边界_恰好等于可录_低一分不录且不强行录满() {
        Student atLine = student(100, 700, 1);
        Student belowLine = student(101, 699, 2);
        Dataset dataset = dataset(
                List.of(atLine, belowLine),
                List.of(quotaPlan(200, 2, 700)),
                List.of(volunteer(100), volunteer(101))
        );

        Executed executed = execute(dataset);

        assertThat(executed.state().isAdmitted(100)).isTrue();
        assertThat(executed.state().isAdmitted(101)).isFalse();
        assertThat(executed.state().skipLogs()).anySatisfy(log -> {
            assertThat(log.studentId()).isEqualTo(101);
            assertThat(log.seq()).isEqualTo(1);
            assertThat(log.reasonCode()).isEqualTo(ReasonCode.BELOW_LINE);
        });
        // 只录 1 人，余额剩 1，不强行补满
        assertThat(executed.result().admittedCount()).isEqualTo(1);
        assertThat(executed.state().balance(200).admitted()).isEqualTo(1);
        assertThat(executed.state().balance(200).remain()).isEqualTo(1);
        executed.state().balances().forEach(PlanBalance::verify);
    }

    @Test
    void T09_无人报考_零录取且余额保持初始() {
        Student noVolunteer = student(100, 700, 1);
        Dataset dataset = dataset(
                List.of(noVolunteer),
                List.of(quotaPlan(200, 2, 600)),
                List.of()
        );

        Executed executed = execute(dataset);

        assertThat(executed.result().admittedCount()).isZero();
        assertThat(executed.result().planCount()).isEqualTo(1);
        assertThat(executed.state().admissions()).isEmpty();
        assertThat(executed.state().balance(200).admitted()).isZero();
        assertThat(executed.state().balance(200).remain()).isEqualTo(2);
        assertThat(executed.state().skipLogs()).anySatisfy(log -> {
            assertThat(log.studentId()).isEqualTo(100);
            assertThat(log.reasonCode()).isEqualTo(ReasonCode.NO_VOLUNTEER);
        });
        executed.state().balances().forEach(PlanBalance::verify);
    }

    @Test
    void 前批已录取者不参与本批_不产生第二条录取() {
        Dataset dataset = Fixtures.s1();
        RunState state = Fixtures.state(dataset);
        // 模拟 C03（102，730 分）已在第一批录取
        state.studentState(102).markAdmitted(Batch.FIRST.code(), 2, 999);

        List<Candidate> candidates = CandidateFactory.build(
                dataset, state, Batch.SECOND.code(), Fixtures.YEAR);
        BatchResult result = new SecondBatchRunner().run(
                candidates, new DatasetPlanResolver(dataset), state, Fixtures.PARAMS, Fixtures.YEAR);

        assertThat(state.admissions()).extracting(AdmissionRecord::studentId).doesNotContain(102L);
        assertThat(state.skipLogs()).anySatisfy(log -> {
            assertThat(log.studentId()).isEqualTo(102);
            assertThat(log.reasonCode()).isEqualTo(ReasonCode.ALREADY_ADMITTED);
        });
        assertThat(result.admittedCount()).isEqualTo(4);
        assertThat(state.balance(200).admitted()).isEqualTo(1);
    }

    @Test
    void 同一考生同批至多一条录取记录() {
        Executed executed = execute(Fixtures.s1());

        assertThat(executed.state().admissions()).hasSize(4);
        assertThat(executed.state().admissions()).extracting(AdmissionRecord::studentId)
                .doesNotHaveDuplicates()
                .containsExactlyInAnyOrder(100L, 102L, 103L, 104L);
        executed.state().balances().forEach(PlanBalance::verify);
    }

    // ---------- 夹具 ----------

    private static Student student(long id, int score, int tieNo) {
        return new Student(id, "C" + id, "考生" + id, JUNIOR, score, tieNo);
    }

    private static Plan quotaPlan(long id, int quota, Integer controlLine) {
        return new Plan(id, "P-A-" + id, Fixtures.YEAR, SCHOOL, Batch.SECOND.code(),
                PlanCategory.QUOTA, JUNIOR, quota, controlLine);
    }

    private static Volunteer volunteer(long studentId) {
        return new Volunteer(Fixtures.YEAR, studentId, Batch.SECOND.code(), 1, SCHOOL);
    }

    private static Dataset dataset(List<Student> students, List<Plan> plans, List<Volunteer> volunteers) {
        return new Dataset(
                "second-batch-rules-test",
                Fixtures.YEAR,
                "SECOND-BATCH-RULES",
                List.of(new HighSchool(SCHOOL, "S-A", "A 中学", "示范性公办高中", 3, 8, false)),
                List.of(new JuniorSchool(JUNIOR, "J-甲", "甲初中")),
                students,
                plans,
                List.of(),
                volunteers
        );
    }

    private static Executed execute(Dataset dataset) {
        RunState state = Fixtures.state(dataset);
        List<Candidate> candidates = CandidateFactory.build(
                dataset, state, Batch.SECOND.code(), Fixtures.YEAR);
        BatchResult result = new SecondBatchRunner().run(
                candidates, new DatasetPlanResolver(dataset), state, Fixtures.PARAMS, Fixtures.YEAR);
        return new Executed(state, result);
    }

    private record Executed(RunState state, BatchResult result) {
    }
}
