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

    /** S2 四批贯通场景（docs/testdata/S2_四批贯通_输入.md）。考生 id = 100 + 编号，计划 id = 200 + 序号。 */
    public static Dataset s2() {
        List<HighSchool> highs = List.of(
                new HighSchool(1, "H-01", "岭南附中", "示范性公办高中", 3, 10, true),
                new HighSchool(2, "H-02", "越秀实验", "示范性公办高中", 3, 2, false),
                new HighSchool(3, "H-03", "珠江中学", "普通公办高中", 4, 3, false),
                new HighSchool(4, "H-04", "白云实验", "普通公办高中", 4, 2, false)
        );
        List<JuniorSchool> juniors = List.of(
                new JuniorSchool(10, "J-01", "育才初中"),
                new JuniorSchool(11, "J-02", "明德初中")
        );
        List<Student> students = List.of(
                new Student(100, "C01", "陈一诺", 10, 735, 1),
                new Student(101, "C02", "林子涵", 11, 726, 1),
                new Student(102, "C03", "王梓萱", 10, 718, 1),
                new Student(103, "C04", "李昊然", 11, 712, 1),
                new Student(104, "C05", "赵雨桐", 10, 705, 1),
                new Student(105, "C06", "周子墨", 11, 700, 1),
                new Student(106, "C07", "吴思远", 10, 690, 1),
                new Student(107, "C08", "郑欣怡", 10, 690, 2),
                new Student(108, "C09", "孙浩然", 11, 685, 1),
                new Student(109, "C10", "何嘉懿", 10, 680, 1),
                new Student(110, "C11", "徐若曦", 11, 675, 1),
                new Student(111, "C12", "马晨曦", 10, 668, 1),
                new Student(112, "C13", "胡以宁", 11, 660, 1),
                new Student(113, "C14", "朱思齐", 10, 645, 1),
                new Student(114, "C15", "高子涵", 11, 638, 1),
                new Student(115, "C16", "罗文博", 10, 600, 1),
                new Student(116, "C17", "梁安琪", 11, 599, 1)
        );
        List<Plan> plans = List.of(
                new Plan(200, "P-H01-1", YEAR, 1, 1, PlanCategory.SELF_ENROLL, null, 1, 700),
                new Plan(201, "P-H01-2-J1", YEAR, 1, 2, PlanCategory.QUOTA, 10L, 3, 660),
                new Plan(202, "P-H01-2-J2", YEAR, 1, 2, PlanCategory.QUOTA, 11L, 2, 660),
                new Plan(203, "P-H01-3", YEAR, 1, 3, PlanCategory.UNIFIED, null, 4, null),
                new Plan(204, "P-H02-2-J1", YEAR, 2, 2, PlanCategory.QUOTA, 10L, 1, 640),
                new Plan(205, "P-H02-3", YEAR, 2, 3, PlanCategory.UNIFIED, null, 1, null),
                new Plan(206, "P-H03-4", YEAR, 3, 4, PlanCategory.UNIFIED, null, 3, null),
                new Plan(207, "P-H04-4", YEAR, 4, 4, PlanCategory.UNIFIED, null, 2, null)
        );
        List<Qualification> qualifications = List.of(
                new Qualification(1, 104, true, 1),
                new Qualification(1, 102, true, 2),
                new Qualification(1, 103, true, 3),
                new Qualification(1, 105, true, 4),
                new Qualification(1, 101, true, 5)
        );
        List<Volunteer> volunteers = new ArrayList<>(List.of(
                // 第一批：C01 无资格仍填志愿，C03/C05/C06 有资格
                new Volunteer(YEAR, 100, 1, 1, 1),
                new Volunteer(YEAR, 102, 1, 1, 1),
                new Volunteer(YEAR, 104, 1, 1, 1),
                new Volunteer(YEAR, 105, 1, 1, 1),
                // 第二批
                new Volunteer(YEAR, 100, 2, 1, 1),
                new Volunteer(YEAR, 101, 2, 1, 1),
                new Volunteer(YEAR, 102, 2, 1, 1),
                new Volunteer(YEAR, 103, 2, 1, 1),
                new Volunteer(YEAR, 104, 2, 1, 1),
                new Volunteer(YEAR, 105, 2, 1, 1),
                new Volunteer(YEAR, 106, 2, 1, 1),
                new Volunteer(YEAR, 107, 2, 1, 1),
                new Volunteer(YEAR, 108, 2, 1, 1),
                new Volunteer(YEAR, 109, 2, 1, 2),
                new Volunteer(YEAR, 110, 2, 1, 1),
                new Volunteer(YEAR, 111, 2, 1, 2),
                new Volunteer(YEAR, 112, 2, 1, 1),
                new Volunteer(YEAR, 113, 2, 1, 1),
                new Volunteer(YEAR, 115, 2, 1, 1),
                new Volunteer(YEAR, 116, 2, 1, 1),
                // 第三批
                new Volunteer(YEAR, 100, 3, 1, 1),
                new Volunteer(YEAR, 104, 3, 1, 1),
                new Volunteer(YEAR, 105, 3, 1, 2),
                new Volunteer(YEAR, 107, 3, 1, 1),
                new Volunteer(YEAR, 108, 3, 1, 2),
                new Volunteer(YEAR, 110, 3, 1, 2),
                new Volunteer(YEAR, 110, 3, 2, 1),
                new Volunteer(YEAR, 111, 3, 1, 2),
                new Volunteer(YEAR, 111, 3, 2, 1),
                new Volunteer(YEAR, 112, 3, 1, 1),
                new Volunteer(YEAR, 113, 3, 1, 1),
                new Volunteer(YEAR, 114, 3, 1, 1),
                new Volunteer(YEAR, 115, 3, 1, 1),
                new Volunteer(YEAR, 115, 3, 2, 2),
                new Volunteer(YEAR, 116, 3, 1, 1),
                // 第四批
                new Volunteer(YEAR, 108, 4, 1, 3),
                new Volunteer(YEAR, 111, 4, 1, 3),
                new Volunteer(YEAR, 114, 4, 1, 3),
                new Volunteer(YEAR, 115, 4, 1, 3),
                new Volunteer(YEAR, 116, 4, 1, 3)
        ));
        return new Dataset("s2-test", YEAR, "S2", highs, juniors, students, plans,
                qualifications, volunteers);
    }

    public static RunState state(Dataset dataset) {
        return new RunState(
                dataset.students().stream().map(Student::id).toList(),
                dataset.plans()
        );
    }
}
