-- =============================================================================
-- selftest.sql —— 对账脚本自测：构造违规数据，验证 reconcile.sql 能抓到问题
-- 用法（同一连接内依次执行，最后回滚，不留脏数据）：
--   mysql -uroot -p zhongkao -e "source selftest.sql; source reconcile.sql; ROLLBACK;"
-- 期望：C2 / C6 / C7 / C10 / C11 五项 passed = 0，其余 passed = 1
-- 说明：C1 由表级 CHECK 兜底（无法造出违反等式且能入库的行），
--       C4 由 uk_result_student 兜底，C5/C8 依赖唯一键与 CHECK 联立，故此处不重复构造。
-- =============================================================================
SET NAMES utf8mb4;
START TRANSACTION;

SET @dv := 'SELFTEST-DV-2026';

INSERT INTO school (school_no, data_version, name, school_type, has_batch1, has_batch2, has_batch3, has_batch4)
VALUES ('T001', @dv, '测试高中A', 'SENIOR', 1, 0, 1, 0),
       ('T002', @dv, '测试初中B', 'JUNIOR', 0, 0, 0, 0);
SET @s1 = (SELECT id FROM school WHERE data_version = @dv AND school_no = 'T001');
SET @j1 = (SELECT id FROM school WHERE data_version = @dv AND school_no = 'T002');

INSERT INTO student (student_no, data_version, name, year, junior_school_id, total_score, tie_seq)
VALUES ('ST001', @dv, '甲', 2026, @j1, 700, 1);
SET @st1 = LAST_INSERT_ID();

INSERT INTO plan (year, data_version, school_id, batch, category, capacity, control_line)
VALUES (2026, @dv, @s1, 1, 'SELF_ENROLL', 5, 600),
       (2026, @dv, @s1, 3, 'UNIFIED', 10, NULL);
SET @p1 = (SELECT id FROM plan WHERE data_version = @dv AND school_id = @s1 AND batch = 1);
SET @p3 = (SELECT id FROM plan WHERE data_version = @dv AND school_id = @s1 AND batch = 3);

INSERT INTO admission_run (year, mode, status, data_version, l_min, g1, delta, score_max)
VALUES (2026, 'FULL', 'FINISHED', @dv, 600, 720, 40, 810);
SET @run = LAST_INSERT_ID();

-- 违规 1（C7）：第一批余额 5 未结转
INSERT INTO plan_balance (run_id, plan_id, initial, transferred_in, transferred_out, admitted, remaining)
VALUES (@run, @p1, 5, 0, 0, 0, 5);

-- 违规 2（C2）：第三批 admitted=3，但明细没有对应行
INSERT INTO plan_balance (run_id, plan_id, initial, transferred_in, transferred_out, admitted, remaining)
VALUES (@run, @p3, 10, 0, 0, 3, 7);

-- 违规 3（C6）：考生标为已录取，但 admission_result 无行
INSERT INTO run_student_status (run_id, student_id, admitted, admitted_batch, admitted_school_id)
VALUES (@run, @st1, 1, 1, @s1);

-- 违规 4（C10）：录取明细存在，但没有对应 ADMITTED 日志
--   另造一名考生，使 C6 的状态计数与明细计数仍不相等（2 vs 1），保持 C6 违规
INSERT INTO student (student_no, data_version, name, year, junior_school_id, total_score, tie_seq)
VALUES ('ST002', @dv, '乙', 2026, @j1, 690, 2);
SET @st2 = LAST_INSERT_ID();
INSERT INTO choice (year, data_version, student_id, batch, seq, target_school_id)
VALUES (2026, @dv, @st2, 1, 1, @s1);
SET @c2 = LAST_INSERT_ID();
INSERT INTO run_student_status (run_id, student_id, admitted, admitted_batch, admitted_school_id)
VALUES (@run, @st2, 1, 1, @s1);
INSERT INTO admission_result (run_id, student_id, batch, plan_id, school_id,
                              choice_id, choice_seq, order_no, score, tie_seq)
VALUES (@run, @st2, 1, @p1, @s1, @c2, 1, 1, 690, 2);

-- 违规 5（C11）：批次执行状态乱序
--   第 1 批仍是 PENDING，却把第 3 批标成 DONE；
--   (a) 跳批命中 1 条，(c) FULL+FINISHED 但 DONE 行数 1≠4 命中 1 条，共 2 条
INSERT INTO run_batch (run_id, batch, status, started_at, finished_at)
VALUES (@run, 1, 'PENDING', NULL, NULL),
       (@run, 3, 'DONE', NOW(), NOW());

SELECT '=== 自测数据已就绪：接着执行 reconcile.sql，期望 C2/C6/C7/C10/C11 passed=0 ===' AS note;
-- 不提交：由调用方执行 ROLLBACK
