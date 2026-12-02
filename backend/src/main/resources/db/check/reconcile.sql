-- =============================================================================
-- reconcile.sql —— 计划守恒与冗余数据对账
-- 用途：投档结束后逐项核对「初始 + 转入 − 转出 = 录取 + 剩余」及关联一致性
-- 用法：
--   全量核对（所有运行）：  mysql -uroot -p zhongkao < reconcile.sql
--   单次运行核对：          mysql -uroot -p zhongkao -e "SET @run_id = 3; source .../reconcile.sql"
-- 输出：check_name / passed / violations / hint
--   passed = 1 表示该项无违规行；violations 为违规行数
-- 说明：本脚本只读，不修改任何业务数据；发现违规由对账工具（4.5）决定修复或重跑
-- =============================================================================

SET NAMES utf8mb4;
SET @run_id := IFNULL(@run_id, 0);   -- 0 = 全部运行

-- ---------------------------------------------------------------------------
-- C1 余额守恒：remaining = initial + transferred_in - transferred_out - admitted
--    表级 CHECK 已约束，此处重算防止约束被绕过或历史数据异常
-- ---------------------------------------------------------------------------
SELECT 'C1_balance_equation' AS check_name,
       IF(violations = 0, 1, 0) AS passed,
       violations,
       'remaining 必须等于 initial+transferred_in-transferred_out-admitted' AS hint
FROM (
    SELECT COUNT(*) AS violations
    FROM plan_balance
    WHERE (@run_id = 0 OR run_id = @run_id)
      AND remaining <> initial + transferred_in - transferred_out - admitted
) t;

-- ---------------------------------------------------------------------------
-- C2 余额 vs 录取明细：plan_balance.admitted 必须等于 admission_result 实际行数
-- ---------------------------------------------------------------------------
SELECT 'C2_balance_vs_result' AS check_name,
       IF(violations = 0, 1, 0) AS passed,
       violations,
       'plan_balance.admitted 与 admission_result 按 plan 计数不一致' AS hint
FROM (
    SELECT COUNT(*) AS violations
    FROM plan_balance b
    LEFT JOIN (
        SELECT run_id, plan_id, COUNT(*) AS cnt
        FROM admission_result
        GROUP BY run_id, plan_id
    ) r ON r.run_id = b.run_id AND r.plan_id = b.plan_id
    WHERE (@run_id = 0 OR b.run_id = @run_id)
      AND b.admitted <> IFNULL(r.cnt, 0)
) t;

-- ---------------------------------------------------------------------------
-- C3 余额 vs 结转流水：transferred_in/out 必须等于 transfer_log 汇总
-- ---------------------------------------------------------------------------
SELECT 'C3_balance_vs_transfer' AS check_name,
       IF(violations = 0, 1, 0) AS passed,
       violations,
       'plan_balance.transferred_in/out 与 transfer_log 汇总不一致' AS hint
FROM (
    SELECT COUNT(*) AS violations
    FROM (
        SELECT b.run_id, b.plan_id, b.transferred_in, b.transferred_out,
               IFNULL(t_in.amt, 0)  AS log_in,
               IFNULL(t_out.amt, 0) AS log_out
        FROM plan_balance b
        LEFT JOIN (SELECT run_id, target_plan_id AS plan_id, SUM(amount) amt
                   FROM transfer_log GROUP BY run_id, target_plan_id) t_in
               ON t_in.run_id = b.run_id AND t_in.plan_id = b.plan_id
        LEFT JOIN (SELECT run_id, source_plan_id AS plan_id, SUM(amount) amt
                   FROM transfer_log GROUP BY run_id, source_plan_id) t_out
               ON t_out.run_id = b.run_id AND t_out.plan_id = b.plan_id
        WHERE (@run_id = 0 OR b.run_id = @run_id)
    ) x
    WHERE x.transferred_in <> x.log_in OR x.transferred_out <> x.log_out
) t;

-- ---------------------------------------------------------------------------
-- C4 每人最多录取一次：同一运行同一考生出现两条录取即违规
-- ---------------------------------------------------------------------------
SELECT 'C4_one_admission_per_student' AS check_name,
       IF(violations = 0, 1, 0) AS passed,
       violations,
       '同一考生在同一运行中被录取多次' AS hint
FROM (
    SELECT COUNT(*) AS violations
    FROM (
        SELECT run_id, student_id
        FROM admission_result
        GROUP BY run_id, student_id
        HAVING COUNT(*) > 1
    ) x
    WHERE (@run_id = 0 OR x.run_id = @run_id)
) t;

-- ---------------------------------------------------------------------------
-- C5 录取必须有有效志愿：choice 存在且 考生/批次/目标高中 与明细一致
-- ---------------------------------------------------------------------------
SELECT 'C5_admission_has_valid_choice' AS check_name,
       IF(violations = 0, 1, 0) AS passed,
       violations,
       '录取明细的 choice_id 缺失或与考生/批次/高中不匹配' AS hint
FROM (
    SELECT COUNT(*) AS violations
    FROM admission_result r
    LEFT JOIN choice c ON c.id = r.choice_id
    WHERE (@run_id = 0 OR r.run_id = @run_id)
      AND (c.id IS NULL
           OR c.student_id <> r.student_id
           OR c.batch <> r.batch
           OR c.target_school_id <> r.school_id)
) t;

-- ---------------------------------------------------------------------------
-- C6 考生状态与录取明细一致：run_student_status.admitted=1 的数量 = 明细行数
-- ---------------------------------------------------------------------------
SELECT 'C6_status_vs_result' AS check_name,
       IF(violations = 0, 1, 0) AS passed,
       violations,
       'run_student_status 的已录取标记与 admission_result 数量不一致' AS hint
FROM (
    SELECT COUNT(*) AS violations
    FROM (
        SELECT s.run_id,
               SUM(s.admitted) AS status_cnt,
               IFNULL(r.cnt, 0) AS result_cnt
        FROM run_student_status s
        LEFT JOIN (SELECT run_id, COUNT(*) cnt FROM admission_result GROUP BY run_id) r
               ON r.run_id = s.run_id
        WHERE (@run_id = 0 OR s.run_id = @run_id)
        GROUP BY s.run_id, r.cnt
    ) x
    WHERE x.status_cnt <> x.result_cnt
) t;

-- ---------------------------------------------------------------------------
-- C7 一、二批不得留余额：结转过一次后 remaining 必须为 0（余缺不互转）
-- ---------------------------------------------------------------------------
SELECT 'C7_batch12_no_remainder' AS check_name,
       IF(violations = 0, 1, 0) AS passed,
       violations,
       '第一、二批计划结束后仍有剩余名额未结转' AS hint
FROM (
    SELECT COUNT(*) AS violations
    FROM plan_balance b
    JOIN plan p ON p.id = b.plan_id
    WHERE (@run_id = 0 OR b.run_id = @run_id)
      AND p.batch IN (1, 2)
      AND b.remaining <> 0
) t;

-- ---------------------------------------------------------------------------
-- C8 结转合法性：只允许 1/2 → 3；单次结转量不得超过来源计划可转出名额
-- ---------------------------------------------------------------------------
SELECT 'C8_transfer_rule' AS check_name,
       IF(violations = 0, 1, 0) AS passed,
       violations,
       '结转方向非 1/2→3，或结转量超过来源计划剩余' AS hint
FROM (
    SELECT COUNT(*) AS violations
    FROM transfer_log t
    JOIN plan_balance b
      ON b.run_id = t.run_id AND b.plan_id = t.source_plan_id
    WHERE (@run_id = 0 OR t.run_id = @run_id)
      AND (t.from_batch NOT IN (1, 2)
           OR t.to_batch <> 3
           OR t.amount > b.initial + b.transferred_in - b.admitted
           OR t.amount <> b.transferred_out)
) t;

-- ---------------------------------------------------------------------------
-- C9 第二批子计划汇总：仅输出各校二批子计划名额之和，供与导入校验 V-08
--    （各初中子计划之和 = 该校二批计划）交叉核对。
--    说明：plan 表第二批只存子计划行，主计划总额不入库，因此这里不做判定，
--    避免出现「恒真」的假检查项。
-- ---------------------------------------------------------------------------
SELECT data_version, year, school_id,
       SUM(capacity) AS sub_plan_sum,
       COUNT(*)      AS sub_plan_rows
FROM plan
WHERE batch = 2 AND junior_school_id IS NOT NULL
GROUP BY data_version, year, school_id
ORDER BY data_version, year, school_id;

-- ---------------------------------------------------------------------------
-- C10 录取明细与投档日志一致：每条 admission_result 都应有对应 ADMITTED 日志，
--     每条 ADMITTED 日志都应有对应 admission_result（REV-DB-01 §3.8、RD-08）
-- ---------------------------------------------------------------------------
SELECT 'C10_result_vs_log' AS check_name,
       IF(violations = 0, 1, 0) AS passed,
       violations,
       '录取明细与 ADMITTED 日志不一致（缺日志或日志多出）' AS hint
FROM (
    SELECT COUNT(*) AS violations
    FROM (
        SELECT r.run_id, r.student_id
        FROM admission_result r
        LEFT JOIN admission_log l
               ON l.run_id = r.run_id AND l.student_id = r.student_id
              AND l.outcome = 'ADMITTED'
        WHERE (@run_id = 0 OR r.run_id = @run_id)
          AND l.id IS NULL
        UNION ALL
        SELECT l.run_id, l.student_id
        FROM admission_log l
        LEFT JOIN admission_result r
               ON r.run_id = l.run_id AND r.student_id = l.student_id
        WHERE (@run_id = 0 OR l.run_id = @run_id)
          AND l.outcome = 'ADMITTED'
          AND r.id IS NULL
    ) x
) t;

-- ---------------------------------------------------------------------------
-- C11 批次执行状态与顺序（REV-DB-01 一票否决项 ⑦ 的对账落点）
--     (a) DONE 的批次，其前置批次必须同为 DONE（不允许跳批）
--     (b) BATCH 模式一次运行只能有一个批次行
--     (c) FULL 模式已完成的运行，四个批次必须全部 DONE
-- ---------------------------------------------------------------------------
SELECT 'C11_run_batch_order' AS check_name,
       IF(violations = 0, 1, 0) AS passed,
       violations,
       '批次执行状态乱序或缺失：跳批、BATCH 多批次、或 FULL 完成但四批未全 DONE' AS hint
FROM (
    SELECT COUNT(*) AS violations
    FROM (
        -- (a) 跳批：存在 batch 更小但状态不是 DONE 的行
        SELECT rb.run_id, rb.batch
        FROM run_batch rb
        WHERE (@run_id = 0 OR rb.run_id = @run_id)
          AND rb.status = 'DONE'
          AND EXISTS (
              SELECT 1
              FROM run_batch p
              WHERE p.run_id = rb.run_id
                AND p.batch < rb.batch
                AND p.status <> 'DONE'
          )
        UNION ALL
        -- (b) BATCH 运行出现多于一行的批次记录
        SELECT rb.run_id, MIN(rb.batch)
        FROM run_batch rb
        JOIN admission_run ar ON ar.id = rb.run_id
        WHERE (@run_id = 0 OR rb.run_id = @run_id)
          AND ar.mode = 'BATCH'
        GROUP BY rb.run_id
        HAVING COUNT(*) > 1
        UNION ALL
        -- (c) FULL 且 FINISHED 的运行，DONE 的批次行数必须为 4
        SELECT ar.id, 0
        FROM admission_run ar
        WHERE (@run_id = 0 OR ar.id = @run_id)
          AND ar.mode = 'FULL'
          AND ar.status = 'FINISHED'
          AND (SELECT COUNT(*) FROM run_batch rb
               WHERE rb.run_id = ar.id AND rb.status = 'DONE') <> 4
    ) x
) t;

-- ---------------------------------------------------------------------------
-- 明细输出：逐运行汇总，便于人工核对
-- ---------------------------------------------------------------------------
SELECT b.run_id,
       SUM(b.initial)          AS initial_total,
       SUM(b.transferred_in)   AS transferred_in_total,
       SUM(b.transferred_out)  AS transferred_out_total,
       SUM(b.admitted)         AS admitted_total,
       SUM(b.remaining)        AS remaining_total,
       IF(SUM(b.remaining) = SUM(b.initial) + SUM(b.transferred_in)
                             - SUM(b.transferred_out) - SUM(b.admitted),
          1, 0)                AS global_equation_ok
FROM plan_balance b
WHERE (@run_id = 0 OR b.run_id = @run_id)
GROUP BY b.run_id;
