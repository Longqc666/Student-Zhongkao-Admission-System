package com.zhongkao.admission.validation;

import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.Plan;
import com.zhongkao.admission.domain.PlanCategory;
import com.zhongkao.admission.domain.Student;
import com.zhongkao.admission.domain.Volunteer;
import com.zhongkao.admission.engine.Fixtures;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DatasetValidatorTest {
    private final DatasetValidator validator = new DatasetValidator();

    @Test
    void S1输入通过校验() {
        ValidationResult result = validator.validate(Fixtures.s1(), Fixtures.PARAMS, Fixtures.YEAR);
        assertThat(result.valid()).isTrue();
        assertThat(result.warnings()).isEmpty();
    }

    @Test
    void 同一总分同分序号重复被拒() {
        Dataset base = Fixtures.s1();
        List<Student> students = new ArrayList<>(base.students());
        students.add(new Student(105, "C06", "甲生六", 10, 690, 3));
        Dataset dataset = copy(base, students, base.plans(), base.volunteers());
        ValidationResult result = validator.validate(dataset, Fixtures.PARAMS, Fixtures.YEAR);
        assertThat(result.errors()).anySatisfy(issue -> {
            assertThat(issue.code()).isEqualTo("V-03");
            assertThat(issue.entityCode()).isEqualTo("C06");
        });
    }

    @Test
    void 第二批子计划之和不等于分解数被拒() {
        Dataset base = Fixtures.s1();
        List<Plan> plans = base.plans().stream()
                .map(p -> p.id() == 200
                        ? new Plan(p.id(), p.code(), p.year(), p.schoolId(), p.batch(),
                        PlanCategory.QUOTA, p.juniorId(), 2, p.controlLine())
                        : p)
                .toList();
        Dataset dataset = copy(base, base.students(), plans, base.volunteers());
        ValidationResult result = validator.validate(dataset, Fixtures.PARAMS, Fixtures.YEAR);
        assertThat(result.errors()).anySatisfy(issue -> {
            assertThat(issue.code()).isEqualTo("V-08");
            assertThat(issue.entityCode()).isEqualTo("S-A");
        });
    }

    @Test
    void 志愿序号跳号被拒() {
        Dataset base = Fixtures.s1();
        List<Volunteer> volunteers = base.volunteers().stream()
                .map(v -> v.studentId() == 100 && v.batch() == 2
                        ? new Volunteer(v.year(), v.studentId(), v.batch(), 2, v.schoolId())
                        : v)
                .toList();
        Dataset dataset = copy(base, base.students(), base.plans(), volunteers);
        ValidationResult result = validator.validate(dataset, Fixtures.PARAMS, Fixtures.YEAR);
        assertThat(result.errors()).anySatisfy(issue -> {
            assertThat(issue.code()).isEqualTo("V-04");
            assertThat(issue.entityCode()).isEqualTo("C01");
        });
    }

    @Test
    void 无子计划只给警告_不阻止导入() {
        Dataset base = Fixtures.s1();
        List<Plan> plans = base.plans().stream()
                .filter(p -> p.id() != 200)
                .map(p -> p.id() == 201
                        ? new Plan(p.id(), p.code(), p.year(), p.schoolId(), p.batch(),
                        PlanCategory.QUOTA, p.juniorId(), 4, p.controlLine())
                        : p)
                .toList();
        Dataset dataset = copy(base, base.students(), plans, base.volunteers());
        ValidationResult result = validator.validate(dataset, Fixtures.PARAMS, Fixtures.YEAR);
        assertThat(result.valid()).isTrue();
        assertThat(result.warnings()).anySatisfy(issue -> {
            assertThat(issue.code()).isEqualTo("V-06");
            assertThat(issue.entityCode()).isEqualTo("C01");
        });
    }

    @Test
    void 第二批控制线低于L被拒() {
        Dataset base = Fixtures.s1();
        List<Plan> plans = base.plans().stream()
                .map(p -> p.id() == 202
                        ? new Plan(p.id(), p.code(), p.year(), p.schoolId(), p.batch(),
                        PlanCategory.QUOTA, p.juniorId(), p.initialQuota(), 599)
                        : p)
                .toList();
        Dataset dataset = copy(base, base.students(), plans, base.volunteers());
        ValidationResult result = validator.validate(dataset, Fixtures.PARAMS, Fixtures.YEAR);
        assertThat(result.errors()).anySatisfy(issue -> {
            assertThat(issue.code()).isEqualTo("V-07");
            assertThat(issue.entityCode()).isEqualTo("P-B-甲");
        });
    }

    private Dataset copy(Dataset base, List<Student> students, List<Plan> plans, List<Volunteer> volunteers) {
        return new Dataset(base.dataVersion(), base.year(), base.source(),
                base.highSchools(), base.juniorSchools(), students, plans,
                base.qualifications(), volunteers);
    }
}
