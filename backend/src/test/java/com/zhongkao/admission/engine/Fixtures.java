package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.HighSchool;
import com.zhongkao.admission.domain.JuniorSchool;
import com.zhongkao.admission.domain.Plan;
import com.zhongkao.admission.domain.PlanCategory;
import com.zhongkao.admission.domain.Qualification;
import com.zhongkao.admission.domain.RunParams;
import com.zhongkao.admission.domain.Student;
import com.zhongkao.admission.domain.Volunteer;

import java.util.ArrayList;
import java.util.List;

public final class Fixtures {
    public static final int YEAR = 2026;
    public static final RunParams PARAMS = new RunParams(720, 40, 600, 810);

    private Fixtures() {
    }

    public static Dataset s1() {
        List<HighSchool> highs = List.of(
                new HighSchool(1, "S-A", "A 中学", "示范性公办高中", 3, 8, false),
                new HighSchool(2, "S-B", "B 中学", "示范性公办高中", 3, 4, false)
        );
        List<JuniorSchool> juniors = List.of(
                new JuniorSchool(10, "J-甲", "甲初中"),
                new JuniorSchool(11, "J-乙", "乙初中")
        );
        List<Student> students = List.of(
                new Student(100, "C01", "甲生一", 10, 690, 3),
                new Student(101, "C02", "甲生二", 10, 710, 2),
                new Student(102, "C03", "甲生三", 10, 730, 1),
                new Student(103, "C04", "乙生一", 11, 705, 4),
                new Student(104, "C05", "乙生二", 11, 675, 5)
        );
        List<Plan> plans = new ArrayList<>(List.of(
                new Plan(200, "P-A-甲", YEAR, 1, 2, PlanCategory.QUOTA, 10L, 1, 600),
                new Plan(201, "P-A-乙", YEAR, 1, 2, PlanCategory.QUOTA, 11L, 3, 600),
                new Plan(202, "P-B-甲", YEAR, 2, 2, PlanCategory.QUOTA, 10L, 1, 700),
                new Plan(203, "P-B-乙", YEAR, 2, 2, PlanCategory.QUOTA, 11L, 1, 700),
                new Plan(210, "P-A-3", YEAR, 1, 3, PlanCategory.UNIFIED, null, 4, null),
                new Plan(211, "P-B-3", YEAR, 2, 3, PlanCategory.UNIFIED, null, 2, null)
        ));
        List<Volunteer> volunteers = List.of(
                new Volunteer(YEAR, 100, 2, 1, 1),
                new Volunteer(YEAR, 101, 2, 1, 2),
                new Volunteer(YEAR, 101, 2, 2, 1),
                new Volunteer(YEAR, 102, 2, 1, 2),
                new Volunteer(YEAR, 103, 2, 1, 1),
                new Volunteer(YEAR, 104, 2, 1, 1)
        );
        return new Dataset("s1-test", YEAR, "S1", highs, juniors, students, plans, List.of(), volunteers);
    }

    public static Dataset firstBatch() {
        List<HighSchool> highs = List.of(
                new HighSchool(1, "S-A", "A 中学", "示范性公办高中", 3, 10, true)
        );
        List<JuniorSchool> juniors = List.of(
                new JuniorSchool(10, "J-甲", "甲初中")
        );
        List<Student> students = List.of(
                new Student(100, "S1", "考生一", 10, 700, 1),
                new Student(101, "S2", "考生二", 10, 650, 2),
                new Student(102, "S3", "考生三", 10, 800, 3),
                new Student(103, "S4", "考生四", 10, 590, 4),
                new Student(104, "S5", "考生五", 10, 720, 5)
        );
        List<Plan> plans = List.of(
                new Plan(200, "P-A-1", YEAR, 1, 1, PlanCategory.SELF_ENROLL, null, 1, 600),
                new Plan(201, "P-A-2", YEAR, 1, 2, PlanCategory.QUOTA, 10L, 5, 600),
                new Plan(202, "P-A-3", YEAR, 1, 3, PlanCategory.UNIFIED, null, 4, null)
        );
        List<Qualification> qualifications = List.of(
                new Qualification(1, 100, true, 2),
                new Qualification(1, 101, true, 1),
                new Qualification(1, 102, false, null),
                new Qualification(1, 103, true, 3),
                new Qualification(1, 104, true, 4)
        );
        List<Volunteer> volunteers = students.stream()
                .map(s -> new Volunteer(YEAR, s.id(), 1, 1, 1))
                .toList();
        return new Dataset("first-test", YEAR, "FIRST", highs, juniors, students, plans,
                qualifications, volunteers);
    }

    public static RunState state(Dataset dataset) {
        return new RunState(
                dataset.students().stream().map(Student::id).toList(),
                dataset.plans()
        );
    }
}
