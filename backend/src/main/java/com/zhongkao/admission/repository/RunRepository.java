package com.zhongkao.admission.repository;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhongkao.admission.domain.Batch;
import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.ReasonCode;
import com.zhongkao.admission.domain.RunParams;
import com.zhongkao.admission.domain.RunStatus;
import com.zhongkao.admission.domain.SimulationRun;
import com.zhongkao.admission.domain.Student;
import com.zhongkao.admission.engine.AdmissionRecord;
import com.zhongkao.admission.engine.PlanBalance;
import com.zhongkao.admission.engine.RunState;
import com.zhongkao.admission.engine.SkipLog;
import com.zhongkao.admission.engine.StudentAdmissionState;
import com.zhongkao.admission.engine.TransferRecord;
import com.zhongkao.admission.web.dto.AdmissionLogView;
import com.zhongkao.admission.web.dto.AdmissionView;
import com.zhongkao.admission.web.dto.BalanceView;
import com.zhongkao.admission.web.dto.RunStatisticsView;
import com.zhongkao.admission.web.dto.StudentPageView;
import com.zhongkao.admission.web.dto.StudentStatusView;
import com.zhongkao.admission.web.dto.TransferView;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * 运行态（admission_run / run_batch / run_student_status / admission_result /
 * plan_balance / transfer_log / admission_log）的读写，表结构以 #49 V1 为准。
 */
@Repository
public class RunRepository {
    private static final int MAX_BATCHES = 4;
    /** 大批量写入时分块提交，避免单条 JDBC batch 过大。 */
    private static final int INSERT_CHUNK = 5000;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public RunRepository(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public long insertRun(String dataVersion, int year, RunParams params, int totalBatches) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO admission_run(year, mode, batch, status, data_version, l_min, g1, delta, "
                            + "score_max, params_json) VALUES (?, 'FULL', NULL, 'RUNNING', ?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS);
            ps.setInt(1, year);
            ps.setString(2, dataVersion);
            ps.setInt(3, params.l());
            ps.setInt(4, params.g1());
            ps.setInt(5, params.delta());
            ps.setInt(6, params.maxScore());
            ps.setString(7, paramsJson(totalBatches, null));
            return ps;
        }, keyHolder);
        return com.zhongkao.admission.support.GeneratedKeys.id(keyHolder);
    }

    public Optional<SimulationRun> findById(long runId) {
        List<SimulationRun> runs = jdbc.query(
                "SELECT * FROM admission_run WHERE id = ?",
                (rs, rowNum) -> mapRun(rs),
                runId);
        return runs.stream().findFirst();
    }

    public Optional<SimulationRun> lockById(long runId) {
        return jdbc.query("SELECT * FROM admission_run WHERE id = ? FOR UPDATE",
                (rs, rowNum) -> mapRun(rs), runId).stream().findFirst();
    }

    public Optional<SimulationRun> findReusable(String dataVersion, int year, RunParams params, int totalBatches) {
        return jdbc.query(
                "SELECT * FROM admission_run WHERE data_version = ? AND year = ? AND g1 = ? "
                        + "AND delta = ? AND l_min = ? AND score_max = ? AND status = 'FINISHED' "
                        + "ORDER BY id DESC",
                rs -> {
                    while (rs.next()) {
                        if (totalBatches(readParams(rs.getString("params_json"))) == totalBatches) {
                            return Optional.of(mapRun(rs));
                        }
                    }
                    return Optional.empty();
                },
                dataVersion, year, params.g1(), params.delta(), params.l(), params.maxScore());
    }

    private SimulationRun mapRun(java.sql.ResultSet rs) throws java.sql.SQLException {
        Map<String, Object> extra = readParams(rs.getString("params_json"));
        String failure = extra.get("failureReason") == null ? null : String.valueOf(extra.get("failureReason"));
        return new SimulationRun(
                rs.getLong("id"),
                rs.getString("data_version"),
                rs.getInt("year"),
                new RunParams(rs.getInt("g1"), rs.getInt("delta"), rs.getInt("l_min"),
                        rs.getInt("score_max")),
                toStatus(rs.getString("status")),
                failure,
                rs.getTimestamp("started_at").toLocalDateTime(),
                rs.getTimestamp("finished_at") == null ? null
                        : rs.getTimestamp("finished_at").toLocalDateTime());
    }

    public int totalBatches(SimulationRun run) {
        List<String> values = jdbc.query("SELECT params_json FROM admission_run WHERE id = ?",
                (rs, rowNum) -> rs.getString(1), run.id());
        Map<String, Object> extra = readParams(values.isEmpty() ? null : values.get(0));
        return totalBatches(extra);
    }

    public void initRunState(long runId, Dataset dataset) {
        jdbc.update("""
                INSERT INTO run_student_status(run_id, student_id, admitted)
                SELECT ?, id, 0 FROM student WHERE data_version = ?
                """, runId, dataset.dataVersion());
        jdbc.update("""
                INSERT INTO plan_balance(run_id, plan_id, initial, transferred_in, transferred_out, admitted, remaining)
                SELECT ?, id, capacity, 0, 0, 0, capacity FROM plan WHERE data_version = ?
                """, runId, dataset.dataVersion());
        for (int batch = 1; batch <= MAX_BATCHES; batch++) {
            jdbc.update("INSERT INTO run_batch(run_id, batch, status) VALUES (?, ?, 'PENDING')",
                    runId, batch);
        }
    }

    public List<BatchProgress> loadProgress(long runId) {
        return jdbc.query("SELECT rb.batch, rb.status FROM run_batch rb "
                        + "WHERE rb.run_id = ? ORDER BY rb.batch",
                (rs, rowNum) -> {
                    String status = rs.getString("status");
                    return new BatchProgress(rs.getInt("batch"), toBatchStatus(status), "DONE".equals(status));
                },
                runId);
    }

    public BatchProgress progress(long runId, int batch) {
        return loadProgress(runId).stream()
                .filter(row -> row.batch() == batch)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("缺少批次进度: " + batch));
    }

    public void updateProgress(long runId, int batch, String status, boolean ignoredTransferDone) {
        String dbStatus = switch (status) {
            case "RUNNING" -> "RUNNING";
            case "COMPLETED" -> "DONE";
            default -> "PENDING";
        };
        jdbc.update("UPDATE run_batch SET status = ?, started_at = COALESCE(started_at, CURRENT_TIMESTAMP), "
                        + "finished_at = CASE WHEN ? = 'DONE' THEN CURRENT_TIMESTAMP ELSE finished_at END "
                        + "WHERE run_id = ? AND batch = ?",
                dbStatus, dbStatus, runId, batch);
    }

    public RunState loadState(long runId, Dataset dataset) {
        List<StudentAdmissionState> studentStates = jdbc.query(
                """
                SELECT ss.student_id, ss.admitted, ss.admitted_batch, ss.admitted_school_id, ar.plan_id
                FROM run_student_status ss
                LEFT JOIN admission_result ar ON ar.run_id = ss.run_id AND ar.student_id = ss.student_id
                WHERE ss.run_id = ?
                """,
                (rs, rowNum) -> {
                    long studentId = rs.getLong("student_id");
                    boolean admitted = rs.getInt("admitted") == 1;
                    Integer batch = nullableInt(rs, "admitted_batch");
                    Long schoolId = nullableLong(rs, "admitted_school_id");
                    Long planId = admitted ? nullableLong(rs, "plan_id") : null;
                    return new StudentAdmissionState(studentId, admitted, batch, schoolId, planId);
                },
                runId);
        List<PlanBalance> balances = jdbc.query(
                "SELECT * FROM plan_balance WHERE run_id = ?",
                (rs, rowNum) -> new PlanBalance(
                        rs.getLong("plan_id"), rs.getInt("initial"),
                        rs.getInt("transferred_in"), rs.getInt("transferred_out"),
                        rs.getInt("admitted"), rs.getInt("remaining")),
                runId);
        List<AdmissionRecord> admissions = jdbc.query(
                "SELECT * FROM admission_result WHERE run_id = ? ORDER BY order_no",
                (rs, rowNum) -> new AdmissionRecord(
                        rs.getLong("student_id"), rs.getLong("plan_id"), rs.getInt("batch"),
                        rs.getInt("choice_seq"), rs.getLong("order_no"), rs.getInt("score"),
                        rs.getInt("tie_seq")),
                runId);
        List<TransferRecord> transfers = jdbc.query(
                "SELECT * FROM transfer_log WHERE run_id = ? ORDER BY id",
                (rs, rowNum) -> new TransferRecord(
                        rs.getLong("source_plan_id"), rs.getLong("target_plan_id"),
                        rs.getInt("from_batch"), rs.getInt("amount"),
                        RunState.transferKey(rs.getLong("source_plan_id"), rs.getLong("target_plan_id"))),
                runId);
        List<Long> studentIds = dataset.students().stream().map(Student::id).toList();
        return RunState.restore(studentIds, dataset.plans(), studentStates, balances,
                admissions, List.of(), transfers);
    }

    /** 像批次进度一样在同一事务内提交。录取、日志和结转只追加本批产生的记录。 */
    public void persistBatch(long runId, int batch, Dataset dataset, RunState state) {
        List<AdmissionRecord> admissions = state.admissions(batch);
        List<SkipLog> logs = state.skipLogs();
        List<TransferRecord> transfers = state.transferRecords().stream()
                .filter(row -> row.sourceBatch() == batch).toList();

        Set<Long> changedPlans = new HashSet<>();
        admissions.forEach(row -> changedPlans.add(row.planId()));
        for (TransferRecord row : transfers) {
            changedPlans.add(row.sourcePlanId());
            changedPlans.add(row.targetPlanId());
        }

        List<PlanBalance> balances = changedPlans.stream().sorted().map(state::balance).toList();
        writeChunks("""
                UPDATE plan_balance SET transferred_in = ?, transferred_out = ?, admitted = ?, remaining = ?
                WHERE run_id = ? AND plan_id = ?
                """, balances, row -> new Object[]{
                row.transferIn(), row.transferOut(), row.admitted(), row.remain(), runId, row.planId()
        });

        Map<ChoiceKey, Long> choices = admissions.isEmpty() && logs.stream().noneMatch(row -> row.seq() != null)
                ? Map.of() : choiceIds(dataset.dataVersion(), batch);
        writeChunks("""
                INSERT INTO admission_result(run_id, student_id, batch, plan_id, school_id,
                    choice_id, choice_seq, order_no, score, tie_seq) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, admissions, row -> new Object[]{
                runId, row.studentId(), batch, row.planId(), dataset.plan(row.planId()).schoolId(),
                choices.get(new ChoiceKey(row.studentId(), row.seq())), row.seq(),
                row.orderNo(), row.score(), row.tieNo()
        });
        if (!admissions.isEmpty()) {
            jdbc.update("""
                    UPDATE run_student_status ss SET admitted = 1, admitted_batch = ?,
                        admitted_school_id = (SELECT r.school_id FROM admission_result r
                            WHERE r.run_id = ss.run_id AND r.student_id = ss.student_id)
                    WHERE ss.run_id = ? AND ss.student_id IN (
                        SELECT r.student_id FROM admission_result r WHERE r.run_id = ? AND r.batch = ?
                    )
                    """, batch, runId, runId, batch);
        }
        writeChunks("""
                INSERT INTO admission_log(run_id, student_id, batch, plan_id, school_id,
                    choice_id, choice_seq, outcome, reason_code, remain_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, logs, row -> {
            Long choiceId = row.seq() == null || row.schoolId() == null
                    ? null : choices.get(new ChoiceKey(row.studentId(), row.seq()));
            String outcome = row.reasonCode() == ReasonCode.ALREADY_ADMITTED
                    || row.reasonCode() == ReasonCode.NO_VOLUNTEER ? "SKIPPED" : "REJECTED";
            return new Object[]{
                    runId, row.studentId(), row.batch(), row.planId(), row.schoolId(), choiceId,
                    row.seq(), outcome, row.reasonCode().name(), row.remainBefore()
            };
        });
        writeChunks("""
                INSERT INTO transfer_log(run_id, from_batch, to_batch, source_plan_id,
                    target_plan_id, amount) VALUES (?, ?, ?, ?, ?, ?)
                """, transfers, row -> new Object[]{
                runId, batch, Batch.THIRD.code(), row.sourcePlanId(), row.targetPlanId(), row.qty()
        });
    }

    public void updateRun(long runId, RunStatus status, int currentBatch, Integer reconcileIssueCount,
                          String failureReason, boolean completed) {
        String dbStatus = switch (status) {
            case COMPLETED -> "FINISHED";
            case RECONCILE_FAILED -> "FAILED";
            default -> "RUNNING";
        };
        int totalBatches = jdbc.query("SELECT params_json FROM admission_run WHERE id = ?",
                rs -> rs.next() ? totalBatches(readParams(rs.getString(1))) : 2, runId);
        jdbc.update("UPDATE admission_run SET status = ?, "
                        + "finished_at = CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE finished_at END, "
                        + "params_json = ? WHERE id = ?",
                dbStatus, completed ? 1 : 0,
                paramsJson(totalBatches, failureReason), runId);
    }

    private static int totalBatches(Map<String, Object> extra) {
        Object value = extra.get("totalBatches");
        return value instanceof Number number ? number.intValue() : 2;
    }

    public List<AdmissionView> admissions(long runId, Integer batch) {
        String sql = "SELECT r.*, s.student_no, s.name AS student_name, p.batch AS plan_batch, "
                + "p.plan_no, p.category, hs.school_no, hs.name AS school_name, js.school_no AS junior_no "
                + "FROM admission_result r "
                + "JOIN student s ON s.id = r.student_id "
                + "JOIN plan p ON p.id = r.plan_id "
                + "JOIN school hs ON hs.id = p.school_id "
                + "LEFT JOIN school js ON js.id = p.junior_school_id "
                + "WHERE r.run_id = ?"
                + (batch == null ? "" : " AND r.batch = ?")
                + " ORDER BY r.order_no";
        Object[] args = batch == null ? new Object[]{runId} : new Object[]{runId, batch};
        return jdbc.query(sql,
                (rs, rowNum) -> new AdmissionView(
                        rs.getLong("student_id"), rs.getString("student_no"),
                        rs.getString("student_name"), rs.getLong("plan_id"),
                        planCode(rs), rs.getString("school_no"), rs.getString("school_name"),
                        rs.getInt("batch"), rs.getInt("choice_seq"), rs.getLong("order_no"),
                        rs.getInt("score"), rs.getInt("tie_seq")),
                args);
    }


    /** 录取明细按投档顺序流式写 CSV；不把全部行一次性读入内存。 */
    public void exportAdmissions(long runId, Writer writer) throws IOException {
        String sql = "SELECT r.order_no, s.student_no, s.name AS student_name, r.score, r.tie_seq, r.batch, "
                + "r.choice_seq, hs.school_no, hs.name AS school_name, p.plan_no "
                + "FROM admission_result r "
                + "JOIN student s ON s.id = r.student_id "
                + "JOIN plan p ON p.id = r.plan_id "
                + "JOIN school hs ON hs.id = p.school_id "
                + "WHERE r.run_id = ? ORDER BY r.order_no";
        jdbc.query(sql, rs -> {
            try {
                writer.write(String.join(",",
                        String.valueOf(rs.getLong("order_no")),
                        csv(rs.getString("student_no")),
                        csv(rs.getString("student_name")),
                        String.valueOf(rs.getInt("score")),
                        String.valueOf(rs.getInt("tie_seq")),
                        String.valueOf(rs.getInt("batch")),
                        String.valueOf(rs.getInt("choice_seq")),
                        csv(rs.getString("school_no")),
                        csv(rs.getString("school_name")),
                        csv(rs.getString("plan_no"))));
                writer.write("\r\n");
            } catch (IOException exception) {
                throw new UncheckedIOException(exception);
            }
        }, runId);
    }

    private static String csv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
    public List<BalanceView> balances(long runId) {
        return jdbc.query("SELECT b.*, p.batch AS plan_batch, p.plan_no, p.category, hs.school_no, hs.name AS school_name, "
                        + "js.school_no AS junior_no, js.name AS junior_name "
                        + "FROM plan_balance b "
                        + "JOIN plan p ON p.id = b.plan_id "
                        + "JOIN school hs ON hs.id = p.school_id "
                        + "LEFT JOIN school js ON js.id = p.junior_school_id "
                        + "WHERE b.run_id = ? ORDER BY p.batch, hs.school_no, js.school_no",
                (rs, rowNum) -> new BalanceView(
                        rs.getLong("plan_id"), planCode(rs), rs.getInt("plan_batch"),
                        rs.getString("school_no"), rs.getString("school_name"),
                        rs.getString("junior_no"), rs.getString("junior_name"),
                        rs.getInt("initial"), rs.getInt("transferred_in"),
                        rs.getInt("transferred_out"), rs.getInt("admitted"), rs.getInt("remaining")),
                runId);
    }

    public RunStatisticsView statistics(long runId, String dataVersion) {
        List<RunStatisticsView.PlanStatistic> plans = jdbc.query("""
                SELECT p.plan_no, p.batch, hs.school_no, hs.name AS school_name,
                    (b.initial + b.transferred_in - b.transferred_out) AS effective_quota,
                    COALESCE(a.admitted_count, 0) AS admitted_count, a.min_score,
                    s.student_no, last_row.score, last_row.choice_seq, last_row.tie_seq
                FROM plan_balance b
                JOIN plan p ON p.id = b.plan_id
                JOIN school hs ON hs.id = p.school_id
                LEFT JOIN school js ON js.id = p.junior_school_id
                LEFT JOIN (
                    SELECT plan_id, COUNT(*) AS admitted_count, MIN(score) AS min_score, MAX(order_no) AS last_order
                    FROM admission_result WHERE run_id = ? GROUP BY plan_id
                ) a ON a.plan_id = p.id
                LEFT JOIN admission_result last_row ON last_row.run_id = b.run_id
                    AND last_row.plan_id = p.id AND last_row.order_no = a.last_order
                LEFT JOIN student s ON s.id = last_row.student_id
                WHERE b.run_id = ?
                ORDER BY p.batch, hs.school_no, js.school_no, p.id
                """, (rs, rowNum) -> {
            String studentCode = rs.getString("student_no");
            RunStatisticsView.LastStudent last = studentCode == null ? null
                    : new RunStatisticsView.LastStudent(studentCode, rs.getInt("score"),
                            rs.getInt("choice_seq"), rs.getInt("tie_seq"));
            return new RunStatisticsView.PlanStatistic(
                    planCode(rs), rs.getString("school_no"), rs.getString("school_name"), rs.getInt("batch"),
                    rs.getInt("effective_quota"), rs.getInt("admitted_count"), nullableInt(rs, "min_score"), last);
        }, runId, runId);
        List<RunStatisticsView.ScoreCount> scores = jdbc.query("""
                SELECT score, COUNT(*) AS score_count FROM admission_result WHERE run_id = ? GROUP BY score
                """, (rs, rowNum) -> new RunStatisticsView.ScoreCount(rs.getInt("score"), rs.getLong("score_count")),
                runId);
        long totalStudents = jdbc.queryForObject(
                "SELECT COUNT(*) FROM student WHERE data_version = ?", Long.class, dataVersion);
        return new RunStatisticsView(totalStudents, plans, scores);
    }

    public List<AdmissionLogView> admissionLogs(long runId, String studentCode) {
        return jdbc.query("""
                SELECT l.batch, l.choice_seq, s.school_no, l.reason_code, l.remain_at
                FROM admission_log l
                JOIN student c ON c.id = l.student_id
                LEFT JOIN school s ON s.id = l.school_id
                WHERE l.run_id = ? AND c.student_no = ?
                ORDER BY l.batch, l.choice_seq, l.id
                """,
                (rs, rowNum) -> new AdmissionLogView(rs.getInt("batch"),
                        nullableInt(rs, "choice_seq"), rs.getString("school_no"),
                        rs.getString("reason_code"), nullableInt(rs, "remain_at")),
                runId, studentCode);
    }

    /**
     * 结果查询分页：筛选与分页都在数据库完成，避免把 15 万考生整体读入内存。
     * batch 支持 all、unadmitted、1~4；keyword 匹配考生编号/姓名/初中编号/录取学校名称/计划编号。
     */
    public StudentPageView studentsPage(long runId, String dataVersion, int page, int size,
                                        String keyword, String batch) {
        String normalizedKeyword = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        List<Object> params = new ArrayList<>();
        StringBuilder from = new StringBuilder("FROM student s ");
        from.append("JOIN school js ON js.id = s.junior_school_id ");
        from.append("LEFT JOIN admission_result ar ON ar.run_id = ? AND ar.student_id = s.id ");
        params.add(runId);
        from.append("LEFT JOIN plan p ON p.id = ar.plan_id ");
        from.append("LEFT JOIN school hs ON hs.id = ar.school_id ");
        from.append("WHERE s.data_version = ?");
        params.add(dataVersion);

        StringBuilder where = new StringBuilder();
        if ("unadmitted".equals(batch)) {
            where.append(" AND ar.student_id IS NULL");
        } else if (batch != null && !batch.isBlank() && !"all".equals(batch)) {
            where.append(" AND ar.batch = ?");
            params.add(Integer.parseInt(batch));
        }
        if (!normalizedKeyword.isEmpty()) {
            String pattern = "%" + normalizedKeyword + "%";
            where.append(" AND (LOWER(s.student_no) LIKE ? OR LOWER(s.name) LIKE ?")
                    .append(" OR LOWER(js.school_no) LIKE ? OR LOWER(hs.name) LIKE ?")
                    .append(" OR LOWER(p.plan_no) LIKE ?)");
            for (int index = 0; index < 5; index += 1) {
                params.add(pattern);
            }
        }

        long totalStudents = jdbc.queryForObject(
                "SELECT COUNT(*) FROM student WHERE data_version = ?", Long.class, dataVersion);
        long admittedCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM admission_result WHERE run_id = ?", Long.class, runId);
        long filteredTotal;
        if (!normalizedKeyword.isEmpty()) {
            filteredTotal = jdbc.queryForObject(
                    "SELECT COUNT(*) " + from + where, Long.class, params.toArray());
        } else if ("unadmitted".equals(batch)) {
            filteredTotal = totalStudents - admittedCount;
        } else if ("all".equals(batch)) {
            filteredTotal = totalStudents;
        } else {
            filteredTotal = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM admission_result WHERE run_id = ? AND batch = ?",
                    Long.class, runId, Integer.parseInt(batch));
        }

        String columns = "SELECT s.student_no, s.name, js.school_no AS junior_no, "
                + "s.total_score, s.tie_seq, ar.batch AS admitted_batch, "
                + "hs.school_no AS school_no, hs.name AS school_name, p.plan_no AS plan_no, "
                + "ar.choice_seq AS choice_seq ";
        long offset = (long) (page - 1) * size;
        String select;
        List<Object> pageParams;
        if (normalizedKeyword.isEmpty() && "all".equals(batch)) {
            // 先取本页考生，再关联学校、计划和录取结果。
            select = columns + """
                    FROM (
                        SELECT id, student_no, name, junior_school_id, total_score, tie_seq
                        FROM student WHERE data_version = ? ORDER BY id LIMIT ? OFFSET ?
                    ) s
                    JOIN school js ON js.id = s.junior_school_id
                    LEFT JOIN admission_result ar ON ar.run_id = ? AND ar.student_id = s.id
                    LEFT JOIN plan p ON p.id = ar.plan_id
                    LEFT JOIN school hs ON hs.id = ar.school_id
                    ORDER BY s.id
                    """;
            pageParams = List.of(dataVersion, size, offset, runId);
        } else {
            select = columns + from + where + " ORDER BY s.id LIMIT ? OFFSET ?";
            pageParams = new ArrayList<>(params);
            pageParams.add(size);
            pageParams.add(offset);
        }
        List<StudentStatusView> content = jdbc.query(select, (rs, rowNum) -> {
            Integer admittedBatch = nullableInt(rs, "admitted_batch");
            return new StudentStatusView(
                    rs.getString("student_no"),
                    rs.getString("name"),
                    rs.getString("junior_no"),
                    rs.getInt("total_score"),
                    rs.getInt("tie_seq"),
                    admittedBatch != null,
                    admittedBatch,
                    rs.getString("school_no"),
                    rs.getString("school_name"),
                    rs.getString("plan_no"),
                    nullableInt(rs, "choice_seq"));
        }, pageParams.toArray());

        return new StudentPageView(content, page, size, filteredTotal, totalStudents,
                admittedCount, Math.max(totalStudents - admittedCount, 0));
    }

    public List<TransferView> transfers(long runId) {
        return jdbc.query("SELECT t.*, sp.plan_no AS source_plan_no, tp.plan_no AS target_plan_no "
                        + "FROM transfer_log t "
                        + "JOIN plan sp ON sp.id = t.source_plan_id "
                        + "JOIN school hs ON hs.id = sp.school_id "
                        + "JOIN plan tp ON tp.id = t.target_plan_id "
                        + "JOIN school hs2 ON hs2.id = tp.school_id "
                        + "WHERE t.run_id = ? ORDER BY t.id",
                (rs, rowNum) -> new TransferView(
                        rs.getString("source_plan_no"), rs.getString("target_plan_no"),
                        rs.getInt("from_batch"), rs.getInt("amount"),
                        RunState.transferKey(rs.getLong("source_plan_id"), rs.getLong("target_plan_id")),
                        rs.getTimestamp("created_at").toLocalDateTime()),
                runId);
    }

    private Map<ChoiceKey, Long> choiceIds(String dataVersion, int batch) {
        Map<ChoiceKey, Long> result = new HashMap<>();
        jdbc.query("SELECT id, student_id, seq FROM choice WHERE data_version = ? AND batch = ?",
                rs -> {
                    result.put(new ChoiceKey(rs.getLong("student_id"), rs.getInt("seq")), rs.getLong("id"));
                },
                dataVersion, batch);
        return result;
    }

    private <T> void writeChunks(String sql, List<T> rows, Function<T, Object[]> arguments) {
        for (int start = 0; start < rows.size(); start += INSERT_CHUNK) {
            int end = Math.min(start + INSERT_CHUNK, rows.size());
            jdbc.batchUpdate(sql, rows.subList(start, end).stream().map(arguments).toList());
        }
    }

    private String planCode(java.sql.ResultSet rs) throws java.sql.SQLException {
        return rs.getString("plan_no");
    }

    private String paramsJson(int totalBatches, String failureReason) {
        try {
            Map<String, Object> params = new java.util.LinkedHashMap<>();
            params.put("totalBatches", totalBatches);
            if (failureReason != null) {
                params.put("failureReason", failureReason);
            }
            return objectMapper.writeValueAsString(params);
        } catch (Exception exception) {
            return "{\"totalBatches\":" + totalBatches + "}";
        }
    }

    private Map<String, Object> readParams(String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            var value = objectMapper.readTree(json);
            // H2 将通过 JDBC 绑定的字符串保存在 JSON 字符串中，MySQL 返回 JSON 对象。
            if (value.isTextual()) {
                value = objectMapper.readTree(value.textValue());
            }
            return value.isObject()
                    ? objectMapper.convertValue(value, new com.fasterxml.jackson.core.type.TypeReference<>() {})
                    : Map.of();
        } catch (Exception exception) {
            return Map.of();
        }
    }

    private static RunStatus toStatus(String status) {
        return switch (status) {
            case "FINISHED" -> RunStatus.COMPLETED;
            case "FAILED" -> RunStatus.RECONCILE_FAILED;
            default -> RunStatus.RUNNING;
        };
    }

    private static String toBatchStatus(String status) {
        return "DONE".equals(status) ? "COMPLETED" : status;
    }

    private static Integer nullableInt(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private static Long nullableLong(java.sql.ResultSet rs, String column) throws java.sql.SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    public record BatchProgress(int batch, String status, boolean transferDone) {
    }

    private record ChoiceKey(long studentId, int seq) {
    }
}
