-- =============================================================================
-- V1__init_schema.sql
-- 项目：简化广州中考录取模拟系统
-- 目的：空库一次建全表；重复执行安全（CREATE TABLE IF NOT EXISTS）
-- 依据：docs/数据库设计.md、任务书第四章、需求清单 D-01 ~ D-05 / V-01 ~ V-08
-- 约定：utf8mb4 / utf8mb4_0900_ai_ci；InnoDB；主键 BIGINT UNSIGNED 自增
-- 说明：业务编号（school_no / student_no）用于 CSV 跨表关联，内部关联一律用 id
-- =============================================================================

SET NAMES utf8mb4;

-- -----------------------------------------------------------------------------
-- 1. rule_param 年度录取规则参数（梯度线、控制线、总分上限）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS rule_param (
    year          SMALLINT UNSIGNED NOT NULL COMMENT '录取年度',
    l_min         SMALLINT UNSIGNED NOT NULL COMMENT '最低控制线 L（任务书默认 492）',
    g1            SMALLINT UNSIGNED NOT NULL COMMENT '第一梯度线 G1（任务书默认 712）',
    delta         SMALLINT UNSIGNED NOT NULL DEFAULT 40 COMMENT '梯度间隔 Δ（任务书默认 40）',
    score_max     SMALLINT UNSIGNED NOT NULL DEFAULT 810 COMMENT '总分上限（DEC-03，可配）',
    created_at    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (year),
    CONSTRAINT chk_rule_g1         CHECK (g1 >= l_min),
    CONSTRAINT chk_rule_delta      CHECK (delta > 0),
    CONSTRAINT chk_rule_score_max  CHECK (score_max >= g1)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '年度录取规则参数';

-- -----------------------------------------------------------------------------
-- 2. school 学校（高中与初中同表，school_type 区分）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS school (
    id            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    school_no     VARCHAR(16)     NOT NULL COMMENT '业务编号（CSV 关联键）',
    name          VARCHAR(64)     NOT NULL COMMENT '学校名称',
    school_type   ENUM('JUNIOR','SENIOR') NOT NULL COMMENT 'JUNIOR=初中，SENIOR=高中',
    has_batch1    TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '是否有第一批（自主招生）计划',
    has_batch2    TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '是否有第二批（名额分配）计划',
    has_batch3    TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '是否第三批招生高中',
    has_batch4    TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '是否第四批招生高中',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_school_no (school_no),
    KEY idx_school_type (school_type),
    CONSTRAINT chk_school_batch1  CHECK (has_batch1 IN (0, 1)),
    CONSTRAINT chk_school_batch2  CHECK (has_batch2 IN (0, 1)),
    CONSTRAINT chk_school_batch3  CHECK (has_batch3 IN (0, 1)),
    CONSTRAINT chk_school_batch4  CHECK (has_batch4 IN (0, 1)),
    CONSTRAINT chk_school_seq     CHECK (school_type = 'JUNIOR'
                                         OR has_batch1 + has_batch2 + has_batch3 + has_batch4 > 0),
    CONSTRAINT chk_school_type    CHECK (school_type IN ('JUNIOR', 'SENIOR'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '学校（高中/初中）';

-- -----------------------------------------------------------------------------
-- 3. student 考生
--    uk_student_tie：同分序号在同一总分内唯一（V-03）
--    idx_student_score：投档按「总分降序、同分序号升序」扫描的主路径
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS student (
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    student_no       VARCHAR(16)     NOT NULL COMMENT '考生编号（CSV 关联键）',
    name             VARCHAR(32)     NOT NULL COMMENT '虚构姓名',
    year             SMALLINT UNSIGNED NOT NULL COMMENT '录取年度',
    junior_school_id BIGINT UNSIGNED NOT NULL COMMENT '所属初中',
    total_score      SMALLINT UNSIGNED NOT NULL COMMENT '中考总分',
    tie_seq          INT UNSIGNED    NOT NULL COMMENT '同分序号：越小越优先，同一总分内唯一',
    created_at       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_student_no  (year, student_no),
    UNIQUE KEY uk_student_tie (year, total_score, tie_seq),
    KEY idx_student_score (year, total_score DESC, tie_seq ASC),
    KEY idx_student_junior (junior_school_id),
    CONSTRAINT fk_student_junior FOREIGN KEY (junior_school_id) REFERENCES school (id),
    CONSTRAINT chk_student_tie_seq CHECK (tie_seq > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '考生';

-- -----------------------------------------------------------------------------
-- 4. plan 招生计划
--    junior_school_id 仅第二批子计划使用；NULL 表示非子计划。
--    唯一键包含生成列 junior_key，避免 MySQL 唯一索引对 NULL 可重复的问题。
--    control_line 仅第一、二批必填（DEC-04），第三、四批只用 L。
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS plan (
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    year             SMALLINT UNSIGNED NOT NULL,
    school_id        BIGINT UNSIGNED NOT NULL,
    batch            TINYINT UNSIGNED NOT NULL COMMENT '批次 1~4',
    category         ENUM('SELF_ENROLL', 'QUOTA', 'UNIFIED') NOT NULL
                     COMMENT 'SELF_ENROLL=自主招生；QUOTA=名额分配；UNIFIED=统招',
    capacity         INT UNSIGNED    NOT NULL COMMENT '该批次可分配名额（已按 10%/50%/余数切分）',
    control_line     SMALLINT UNSIGNED NULL COMMENT '计划控制线（一、二批必填，DEC-04）',
    junior_school_id BIGINT UNSIGNED NULL COMMENT '第二批子计划所属初中；其余批次为 NULL',
    junior_key       BIGINT UNSIGNED GENERATED ALWAYS AS (IFNULL(junior_school_id, 0)) STORED,
    created_at       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_plan (year, school_id, batch, category, junior_key),
    KEY idx_plan_batch (year, batch, school_id),
    KEY idx_plan_junior (junior_school_id),
    CONSTRAINT fk_plan_school FOREIGN KEY (school_id) REFERENCES school (id),
    CONSTRAINT fk_plan_junior FOREIGN KEY (junior_school_id) REFERENCES school (id),
    CONSTRAINT chk_plan_batch    CHECK (batch BETWEEN 1 AND 4),
    CONSTRAINT chk_plan_capacity CHECK (capacity >= 0),
    CONSTRAINT chk_plan_line     CHECK (
        (batch IN (1, 2) AND control_line IS NOT NULL) OR
        (batch IN (3, 4) AND control_line IS NULL)
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '招生计划（含第二批子计划）';

-- -----------------------------------------------------------------------------
-- 5. qualification 自主招生资格名单（含校内考核排名）
--    uk_qual_rank：同一高中同一年度内考核排名唯一（V-03）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS qualification (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    year        SMALLINT UNSIGNED NOT NULL,
    school_id   BIGINT UNSIGNED NOT NULL COMMENT '具备自主招生资格的高中',
    student_id  BIGINT UNSIGNED NOT NULL,
    exam_rank   INT UNSIGNED    NOT NULL COMMENT '校内考核排名，越小越优先',
    created_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_qual_student (year, school_id, student_id),
    UNIQUE KEY uk_qual_rank    (year, school_id, exam_rank),
    KEY idx_qual_student (student_id),
    CONSTRAINT fk_qual_school  FOREIGN KEY (school_id)  REFERENCES school (id),
    CONSTRAINT fk_qual_student FOREIGN KEY (student_id) REFERENCES student (id),
    CONSTRAINT chk_qual_rank CHECK (exam_rank > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '自主招生资格名单';

-- -----------------------------------------------------------------------------
-- 6. choice 志愿
--    uk_choice：同一考生同一批次志愿序号不重复（V-04 / DEC-06）
--    chk_choice_seq：批次志愿上限 1 / 3 / 6 / 6
--    resolved_plan_id：导入时解析出的计划（第二批必须解析到子计划），投档直接使用
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS choice (
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    year             SMALLINT UNSIGNED NOT NULL,
    student_id       BIGINT UNSIGNED NOT NULL,
    batch            TINYINT UNSIGNED NOT NULL,
    seq              TINYINT UNSIGNED NOT NULL COMMENT '志愿序号，从 1 连续不重复',
    target_school_id BIGINT UNSIGNED NOT NULL COMMENT '目标高中（导入原始输入）',
    resolved_plan_id BIGINT UNSIGNED NULL COMMENT '解析后的计划；第二批为子计划',
    created_at       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_choice (year, student_id, batch, seq),
    KEY idx_choice_target (year, batch, target_school_id),
    KEY idx_choice_plan (resolved_plan_id),
    CONSTRAINT fk_choice_student FOREIGN KEY (student_id)       REFERENCES student (id),
    CONSTRAINT fk_choice_school  FOREIGN KEY (target_school_id) REFERENCES school (id),
    CONSTRAINT fk_choice_plan    FOREIGN KEY (resolved_plan_id) REFERENCES plan (id),
    CONSTRAINT chk_choice_seq CHECK (
        (batch = 1 AND seq BETWEEN 1 AND 1) OR
        (batch = 2 AND seq BETWEEN 1 AND 3) OR
        (batch IN (3, 4) AND seq BETWEEN 1 AND 6)
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '志愿';

-- -----------------------------------------------------------------------------
-- 7. admission_run 投档运行（一次运行 = 一份独立快照）
--    data_version：输入数据的 SHA-256，用于可重复运行与幂等判定（RD-08）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS admission_run (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    year        SMALLINT UNSIGNED NOT NULL,
    mode        ENUM('FULL', 'BATCH') NOT NULL DEFAULT 'FULL' COMMENT 'FULL=完整四批；BATCH=单批执行',
    batch       TINYINT UNSIGNED NULL COMMENT 'BATCH 模式下执行的批次',
    status      ENUM('RUNNING', 'FINISHED', 'FAILED') NOT NULL DEFAULT 'RUNNING',
    data_version VARCHAR(64) NULL COMMENT '输入快照哈希（SHA-256）',
    params_json JSON NULL COMMENT '运行参数（梯度、Δ 等快照）',
    started_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finished_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_run_year (year, status),
    CONSTRAINT chk_run_mode   CHECK (mode IN ('FULL', 'BATCH')),
    CONSTRAINT chk_run_batch  CHECK (mode = 'FULL' OR batch BETWEEN 1 AND 4)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '投档运行（快照）';

-- -----------------------------------------------------------------------------
-- 8. run_student_status 考生在本次运行中的录取状态（冗余，RD-01）
--    用途：快速判断「前批已录取」，避免每次 join admission_result
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS run_student_status (
    run_id            BIGINT UNSIGNED NOT NULL,
    student_id        BIGINT UNSIGNED NOT NULL,
    admitted          TINYINT(1) NOT NULL DEFAULT 0 COMMENT '0=未录取，1=已录取',
    admitted_batch    TINYINT UNSIGNED NULL,
    admitted_school_id BIGINT UNSIGNED NULL,
    PRIMARY KEY (run_id, student_id),
    KEY idx_rss_batch (run_id, admitted, admitted_batch),
    CONSTRAINT fk_rss_run     FOREIGN KEY (run_id)             REFERENCES admission_run (id),
    CONSTRAINT fk_rss_student FOREIGN KEY (student_id)         REFERENCES student (id),
    CONSTRAINT fk_rss_school  FOREIGN KEY (admitted_school_id) REFERENCES school (id),
    CONSTRAINT chk_rss_admitted CHECK (admitted IN (0, 1)),
    CONSTRAINT chk_rss_consistent CHECK (
        (admitted = 0 AND admitted_batch IS NULL AND admitted_school_id IS NULL) OR
        (admitted = 1 AND admitted_batch IS NOT NULL AND admitted_school_id IS NOT NULL)
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '考生运行状态（冗余）';

-- -----------------------------------------------------------------------------
-- 9. admission_result 录取明细
--    uk_result_student：同一考生在同一运行中最多被录取一次（任务书系统约束 1）
--    idx_result_plan：按计划取「实际录取顺序最后一人」（末位考生）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS admission_result (
    id           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    run_id       BIGINT UNSIGNED NOT NULL,
    student_id   BIGINT UNSIGNED NOT NULL,
    batch        TINYINT UNSIGNED NOT NULL,
    plan_id      BIGINT UNSIGNED NOT NULL,
    school_id    BIGINT UNSIGNED NOT NULL,
    choice_id    BIGINT UNSIGNED NOT NULL COMMENT '命中的志愿记录（保证录取都有有效志愿）',
    choice_seq   TINYINT UNSIGNED NOT NULL COMMENT '命中志愿序号（冗余，便于统计）',
    score        SMALLINT UNSIGNED NOT NULL COMMENT '录取时总分（快照）',
    tie_seq      INT UNSIGNED NOT NULL COMMENT '录取时同分序号（快照）',
    admitted_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_result_student (run_id, student_id),
    KEY idx_result_plan (run_id, plan_id, id),
    KEY idx_result_batch (run_id, batch),
    KEY idx_result_school (run_id, school_id),
    CONSTRAINT fk_res_run     FOREIGN KEY (run_id)     REFERENCES admission_run (id),
    CONSTRAINT fk_res_student FOREIGN KEY (student_id) REFERENCES student (id),
    CONSTRAINT fk_res_plan    FOREIGN KEY (plan_id)    REFERENCES plan (id),
    CONSTRAINT fk_res_school  FOREIGN KEY (school_id)  REFERENCES school (id),
    CONSTRAINT fk_res_choice  FOREIGN KEY (choice_id)  REFERENCES choice (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '录取明细';

-- -----------------------------------------------------------------------------
-- 10. plan_balance 计划余额（冗余，RD-02）
--     守恒式：remaining = initial + transferred_in - transferred_out - admitted
--     对账 SQL 见 db/check/reconcile.sql
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS plan_balance (
    run_id         BIGINT UNSIGNED NOT NULL,
    plan_id        BIGINT UNSIGNED NOT NULL,
    initial        INT UNSIGNED NOT NULL COMMENT '运行开始时该计划可分配名额',
    transferred_in INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '从上一批次转入',
    transferred_out INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '转出到下一批次（仅一、二批）',
    admitted       INT UNSIGNED NOT NULL DEFAULT 0,
    remaining      INT UNSIGNED NOT NULL,
    PRIMARY KEY (run_id, plan_id),
    KEY idx_balance_plan (plan_id),
    CONSTRAINT fk_balance_run  FOREIGN KEY (run_id)  REFERENCES admission_run (id),
    CONSTRAINT fk_balance_plan FOREIGN KEY (plan_id) REFERENCES plan (id),
    CONSTRAINT chk_balance_eq CHECK (
        remaining = initial + transferred_in - transferred_out - admitted
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '计划余额（冗余，含结转）';

-- -----------------------------------------------------------------------------
-- 11. transfer_log 结转流水（RD-03）
--     uk_transfer_once：每个来源计划在每次运行中只结转一次（R-10 幂等）
--     目标计划可重复（多个第二批子计划可汇总转入同一第三批计划）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS transfer_log (
    id             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    run_id         BIGINT UNSIGNED NOT NULL,
    from_batch     TINYINT UNSIGNED NOT NULL COMMENT '来源批次（1 或 2）',
    to_batch       TINYINT UNSIGNED NOT NULL COMMENT '目标批次（固定 3）',
    source_plan_id BIGINT UNSIGNED NOT NULL,
    target_plan_id BIGINT UNSIGNED NOT NULL,
    amount         INT UNSIGNED NOT NULL,
    created_at     DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_transfer_once (run_id, source_plan_id),
    KEY idx_transfer_target (run_id, target_plan_id),
    CONSTRAINT fk_tr_run    FOREIGN KEY (run_id)         REFERENCES admission_run (id),
    CONSTRAINT fk_tr_source FOREIGN KEY (source_plan_id) REFERENCES plan (id),
    CONSTRAINT fk_tr_target FOREIGN KEY (target_plan_id) REFERENCES plan (id),
    CONSTRAINT chk_tr_batch CHECK (from_batch IN (1, 2) AND to_batch = 3),
    CONSTRAINT chk_tr_amount CHECK (amount >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '结转流水（幂等）';
