package com.zhongkao.admission.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 某个数据版本的只读内存视图。
 * 引擎与校验器只依赖本对象，不直接访问数据库。
 *
 * <p>dataVersion 是五张主数据表内容的 SHA-256（DB-01 v1.4），同时承担
 * “同内容重复导入复用同一版本”的幂等键；不再有自增的版本号。</p>
 */
public final class Dataset {
    private final String dataVersion;
    private final int year;
    private final String source;
    private final List<HighSchool> highSchools;
    private final List<JuniorSchool> juniorSchools;
    private final List<Student> students;
    private final List<Plan> plans;
    private final List<Qualification> qualifications;
    private final List<Volunteer> volunteers;

    private final Map<Long, HighSchool> highSchoolById = new LinkedHashMap<>();
    private final Map<String, HighSchool> highSchoolByCode = new HashMap<>();
    private final Map<Long, JuniorSchool> juniorSchoolById = new LinkedHashMap<>();
    private final Map<String, JuniorSchool> juniorSchoolByCode = new HashMap<>();
    private final Map<Long, Student> studentById = new LinkedHashMap<>();
    private final Map<String, Student> studentByCode = new HashMap<>();
    private final Map<Long, Plan> planById = new LinkedHashMap<>();
    private final Map<String, Plan> planByCode = new HashMap<>();
    private final Map<Integer, List<Plan>> plansByBatch = new HashMap<>();
    private final Map<String, Qualification> qualificationBySchoolStudent = new HashMap<>();
    private final Map<String, List<Volunteer>> volunteersByStudentBatch = new HashMap<>();

    public Dataset(String dataVersion, int year, String source,
                   List<HighSchool> highSchools, List<JuniorSchool> juniorSchools,
                   List<Student> students, List<Plan> plans,
                   List<Qualification> qualifications, List<Volunteer> volunteers) {
        this.dataVersion = dataVersion;
        this.year = year;
        this.source = source;
        this.highSchools = List.copyOf(highSchools);
        this.juniorSchools = List.copyOf(juniorSchools);
        this.students = List.copyOf(students);
        this.plans = List.copyOf(plans);
        this.qualifications = List.copyOf(qualifications);
        this.volunteers = List.copyOf(volunteers);

        for (HighSchool school : this.highSchools) {
            highSchoolById.put(school.id(), school);
            highSchoolByCode.put(school.code(), school);
        }
        for (JuniorSchool school : this.juniorSchools) {
            juniorSchoolById.put(school.id(), school);
            juniorSchoolByCode.put(school.code(), school);
        }
        for (Student student : this.students) {
            studentById.put(student.id(), student);
            studentByCode.put(student.code(), student);
        }
        for (Plan plan : this.plans) {
            planById.put(plan.id(), plan);
            planByCode.put(plan.code(), plan);
            plansByBatch.computeIfAbsent(plan.batch(), key -> new ArrayList<>()).add(plan);
        }
        for (List<Plan> batchPlans : plansByBatch.values()) {
            batchPlans.sort((a, b) -> Long.compare(a.id(), b.id()));
        }
        for (Qualification qualification : this.qualifications) {
            qualificationBySchoolStudent.put(key(qualification.schoolId(), qualification.studentId()), qualification);
        }
        for (Volunteer volunteer : this.volunteers) {
            volunteersByStudentBatch
                    .computeIfAbsent(key(volunteer.studentId(), volunteer.batch()), key -> new ArrayList<>())
                    .add(volunteer);
        }
        for (List<Volunteer> list : volunteersByStudentBatch.values()) {
            list.sort((a, b) -> Integer.compare(a.seq(), b.seq()));
        }
    }

    private static String key(long a, long b) {
        return a + ":" + b;
    }

    public String dataVersion() {
        return dataVersion;
    }

    public int year() {
        return year;
    }

    public String source() {
        return source;
    }

    public String payloadHash() {
        return dataVersion;
    }

    public List<HighSchool> highSchools() {
        return highSchools;
    }

    public List<JuniorSchool> juniorSchools() {
        return juniorSchools;
    }

    public List<Student> students() {
        return students;
    }

    public List<Plan> plans() {
        return plans;
    }

    public List<Qualification> qualifications() {
        return qualifications;
    }

    public List<Volunteer> volunteers() {
        return volunteers;
    }

    public HighSchool highSchool(long id) {
        return highSchoolById.get(id);
    }

    public HighSchool highSchoolByCode(String code) {
        return highSchoolByCode.get(code);
    }

    public JuniorSchool juniorSchool(long id) {
        return juniorSchoolById.get(id);
    }

    public JuniorSchool juniorSchoolByCode(String code) {
        return juniorSchoolByCode.get(code);
    }

    public Student student(long id) {
        return studentById.get(id);
    }

    public Student studentByCode(String code) {
        return studentByCode.get(code);
    }

    public Plan plan(long id) {
        return planById.get(id);
    }

    public Plan planByCode(String code) {
        return planByCode.get(code);
    }

    public List<Plan> plans(int batch) {
        return List.copyOf(plansByBatch.getOrDefault(batch, List.of()));
    }

    public Qualification qualification(long schoolId, long studentId) {
        return qualificationBySchoolStudent.get(key(schoolId, studentId));
    }

    public List<Volunteer> volunteers(long studentId, int batch) {
        return List.copyOf(volunteersByStudentBatch.getOrDefault(key(studentId, batch), List.of()));
    }

    public Collection<Student> studentValues() {
        return studentById.values();
    }
}
