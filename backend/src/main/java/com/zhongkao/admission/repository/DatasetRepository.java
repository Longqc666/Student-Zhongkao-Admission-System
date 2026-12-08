package com.zhongkao.admission.repository;

import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.HighSchool;
import com.zhongkao.admission.domain.JuniorSchool;
import com.zhongkao.admission.domain.Plan;
import com.zhongkao.admission.domain.PlanCategory;
import com.zhongkao.admission.domain.Qualification;
import com.zhongkao.admission.domain.Student;
import com.zhongkao.admission.domain.Volunteer;
import com.zhongkao.admission.web.dto.DatasetView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 主数据（school / student / plan / qualification / choice）的落库与装载，
 * 表结构以 #49 的 V1 为准；data_version 为五张表内容的 SHA-256。
 */
@Repository
public class DatasetRepository {
    private final JdbcTemplate jdbc;

    public DatasetRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public boolean exists(String dataVersion) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM school WHERE data_version = ?", Integer.class, dataVersion);
        return count != null && count > 0;
    }

    /**
     * 写入一个数据版本。调用方应先完成校验；同一 dataVersion 已存在时直接返回 false。
     *
     * @return true 表示本次确实写入，false 表示同内容版本已存在（幂等复用）
     */
    public boolean insertDataset(String dataVersion, int year, Dataset dataset) {
        if (exists(dataVersion)) {
            return false;
        }
        Map<String, Long> schoolIds = new HashMap<>();
        Map<String, Long> studentIds = new HashMap<>();
        Map<String, Long> planIds = new LinkedHashMap<>();

        for (HighSchool school : dataset.highSchools()) {
            long id = insertSchool(dataVersion, school.code(), school.name(), "SENIOR",
                    batchFlag(dataset, school, 1) || school.selfEnrollQualified(),
                    batchFlag(dataset, school, 2),
                    school.admitBatch() == 3,
                    school.admitBatch() == 4);
            schoolIds.put(school.code(), id);
        }
        for (JuniorSchool school : dataset.juniorSchools()) {
            long id = insertSchool(dataVersion, school.code(), school.name(), "JUNIOR",
                    false, false, false, false);
            schoolIds.put(school.code(), id);
        }
        for (Student student : dataset.students()) {
            Long juniorId = schoolIds.get(codeOf(dataset, student.juniorId()));
            if (juniorId == null) {
                throw new IllegalStateException("考生所属初中未落库: " + student.code());
            }
            long id = insertStudent(dataVersion, year, student, juniorId);
            studentIds.put(student.code(), id);
        }
        for (Plan plan : dataset.plans()) {
            Long schoolId = schoolIds.get(codeOfSchool(dataset, plan.schoolId()));
            Long juniorId = plan.juniorId() == null ? null : schoolIds.get(codeOfJunior(dataset, plan.juniorId()));
            if (schoolId == null) {
                throw new IllegalStateException("计划所属高中未落库: " + plan.code());
            }
            long id = insertPlan(dataVersion, year, plan, schoolId, juniorId);
            planIds.put(plan.code(), id);
        }
        for (Qualification qualification : dataset.qualifications()) {
            if (!qualification.qualified() || qualification.examRank() == null
                    || qualification.examRank() <= 0) {
                continue;
            }
            Long schoolId = schoolIds.get(codeOfSchool(dataset, qualification.schoolId()));
            Long studentId = studentIds.get(codeOfStudent(dataset, qualification.studentId()));
            if (schoolId == null || studentId == null) {
                continue;
            }
            jdbc.update("INSERT INTO qualification(data_version, year, school_id, student_id, exam_rank) "
                            + "VALUES (?, ?, ?, ?, ?)",
                    dataVersion, year, schoolId, studentId, qualification.examRank());
        }
        for (Volunteer volunteer : dataset.volunteers()) {
            Long studentId = studentIds.get(codeOfStudent(dataset, volunteer.studentId()));
            Long schoolId = schoolIds.get(codeOfSchool(dataset, volunteer.schoolId()));
            if (studentId == null || schoolId == null) {
                continue;
            }
            jdbc.update("INSERT INTO choice(data_version, year, student_id, batch, seq, target_school_id) "
                            + "VALUES (?, ?, ?, ?, ?, ?)",
                    dataVersion, volunteer.year(), studentId, volunteer.batch(), volunteer.seq(), schoolId);
        }
        return true;
    }

    private long insertSchool(String dataVersion, String code, String name, String type,
                              boolean batch1, boolean batch2, boolean batch3, boolean batch4) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO school(school_no, data_version, name, school_type, has_batch1, "
                            + "has_batch2, has_batch3, has_batch4) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, code);
            ps.setString(2, dataVersion);
            ps.setString(3, name);
            ps.setString(4, type);
            ps.setInt(5, batch1 ? 1 : 0);
            ps.setInt(6, batch2 ? 1 : 0);
            ps.setInt(7, batch3 ? 1 : 0);
            ps.setInt(8, batch4 ? 1 : 0);
            return ps;
        }, keyHolder);
        return com.zhongkao.admission.support.GeneratedKeys.id(keyHolder);
    }

    private long insertStudent(String dataVersion, int year, Student student, long juniorId) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO student(student_no, name, year, data_version, junior_school_id, "
                            + "total_score, tie_seq) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, student.code());
            ps.setString(2, student.name());
            ps.setInt(3, year);
            ps.setString(4, dataVersion);
            ps.setLong(5, juniorId);
            ps.setInt(6, student.totalScore());
            ps.setInt(7, student.tieNo());
            return ps;
        }, keyHolder);
        return com.zhongkao.admission.support.GeneratedKeys.id(keyHolder);
    }

    private long insertPlan(String dataVersion, int year, Plan plan, long schoolId, Long juniorId) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO plan(year, data_version, plan_no, school_id, batch, category, capacity, "
                            + "control_line, junior_school_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, year);
            ps.setString(2, dataVersion);
            ps.setString(3, plan.code());
            ps.setLong(4, schoolId);
            ps.setInt(5, plan.batch());
            ps.setString(6, plan.category().name());
            ps.setInt(7, plan.initialQuota());
            if (plan.controlLine() == null) {
                ps.setNull(8, java.sql.Types.SMALLINT);
            } else {
                ps.setInt(8, plan.controlLine());
            }
            if (juniorId == null) {
                ps.setNull(9, java.sql.Types.BIGINT);
            } else {
                ps.setLong(9, juniorId);
            }
            return ps;
        }, keyHolder);
        return com.zhongkao.admission.support.GeneratedKeys.id(keyHolder);
    }

    public Dataset load(String dataVersion) {
        List<HighSchool> highs = jdbc.query(
                "SELECT s.*, "
                        + "(SELECT COALESCE(SUM(p.capacity), 0) FROM plan p WHERE p.data_version = s.data_version "
                        + "  AND p.school_id = s.id) AS total_plan "
                        + "FROM school s WHERE s.data_version = ? AND s.school_type = 'SENIOR' ORDER BY s.id",
                (rs, rowNum) -> new HighSchool(
                        rs.getLong("id"), rs.getString("school_no"), rs.getString("name"),
                        "SENIOR",
                        rs.getInt("has_batch4") == 1 && rs.getInt("has_batch3") == 0 ? 4 : 3,
                        rs.getInt("total_plan"),
                        rs.getInt("has_batch1") == 1),
                dataVersion);
        List<JuniorSchool> juniors = jdbc.query(
                "SELECT * FROM school WHERE data_version = ? AND school_type = 'JUNIOR' ORDER BY id",
                (rs, rowNum) -> new JuniorSchool(
                        rs.getLong("id"), rs.getString("school_no"), rs.getString("name")),
                dataVersion);
        List<Student> students = jdbc.query(
                "SELECT * FROM student WHERE data_version = ? ORDER BY id",
                (rs, rowNum) -> new Student(
                        rs.getLong("id"), rs.getString("student_no"), rs.getString("name"),
                        rs.getLong("junior_school_id"), rs.getInt("total_score"), rs.getInt("tie_seq")),
                dataVersion);
        List<Plan> plans = jdbc.query(
                "SELECT p.*, hs.school_no AS school_no, js.school_no AS junior_no "
                        + "FROM plan p JOIN school hs ON hs.id = p.school_id "
                        + "LEFT JOIN school js ON js.id = p.junior_school_id "
                        + "WHERE p.data_version = ? ORDER BY p.id",
                (rs, rowNum) -> {
                    long juniorRaw = rs.getLong("junior_school_id");
                    Long junior = rs.wasNull() ? null : juniorRaw;
                    int controlRaw = rs.getInt("control_line");
                    Integer control = rs.wasNull() ? null : controlRaw;
                    PlanCategory category = PlanCategory.valueOf(rs.getString("category"));
                    return new Plan(rs.getLong("id"), rs.getString("plan_no"), rs.getInt("year"),
                            rs.getLong("school_id"), rs.getInt("batch"), category, junior,
                            rs.getInt("capacity"), control);
                },
                dataVersion);
        List<Qualification> qualifications = jdbc.query(
                "SELECT * FROM qualification WHERE data_version = ? ORDER BY id",
                (rs, rowNum) -> new Qualification(rs.getLong("school_id"), rs.getLong("student_id"),
                        true, rs.getInt("exam_rank")),
                dataVersion);
        List<Volunteer> volunteers = jdbc.query(
                "SELECT * FROM choice WHERE data_version = ? ORDER BY year, student_id, batch, seq",
                (rs, rowNum) -> new Volunteer(
                        rs.getInt("year"), rs.getLong("student_id"), rs.getInt("batch"),
                        rs.getInt("seq"), rs.getLong("target_school_id")),
                dataVersion);
        int year = jdbc.query(
                "SELECT MAX(year) FROM student WHERE data_version = ?",
                rs -> rs.next() ? rs.getInt(1) : 0, dataVersion);
        String source = "IMPORT";
        return new Dataset(dataVersion, year, source, highs, juniors, students, plans,
                qualifications, volunteers);
    }

    public List<DatasetView> listVersions() {
        return jdbc.query(
                "SELECT dv.data_version, dv.created_at, "
                        + "(SELECT COUNT(*) FROM student s WHERE s.data_version = dv.data_version) AS student_count, "
                        + "(SELECT COUNT(*) FROM school sc WHERE sc.data_version = dv.data_version "
                        + " AND sc.school_type = 'SENIOR') AS school_count, "
                        + "(SELECT COUNT(*) FROM plan p WHERE p.data_version = dv.data_version) AS plan_count "
                        + "FROM (SELECT data_version, MIN(created_at) AS created_at FROM school "
                        + "      GROUP BY data_version) dv "
                        + "ORDER BY dv.created_at DESC",
                (rs, rowNum) -> new DatasetView(
                        rs.getString("data_version"), "IMPORT",
                        rs.getInt("student_count"), rs.getInt("school_count"),
                        rs.getInt("plan_count"),
                        rs.getTimestamp("created_at").toLocalDateTime()));
    }

    private boolean batchFlag(Dataset dataset, HighSchool school, int batch) {
        return dataset.plans(batch).stream().anyMatch(plan -> plan.schoolId() == school.id());
    }

    private String codeOf(Dataset dataset, long juniorId) {
        JuniorSchool school = dataset.juniorSchool(juniorId);
        return school == null ? null : school.code();
    }

    private String codeOfSchool(Dataset dataset, long schoolId) {
        HighSchool school = dataset.highSchool(schoolId);
        return school == null ? null : school.code();
    }

    private String codeOfJunior(Dataset dataset, long juniorId) {
        JuniorSchool school = dataset.juniorSchool(juniorId);
        return school == null ? null : school.code();
    }

    private String codeOfStudent(Dataset dataset, long studentId) {
        Student student = dataset.student(studentId);
        return student == null ? null : student.code();
    }
}
