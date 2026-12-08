-- =============================================================================
-- V1__init_schema.sql
-- 项目：简化广州中考录取模拟系统
-- 目的：空库一次建全表；重复执行安全（CREATE TABLE IF NOT EXISTS）
-- 依据：docs/数据库设计.md、任务书第四章、需求清单 D-01 ~ D-05 / V-01 ~ V-08
-- 约定：utf8mb4 / utf8mb4_0900_ai_ci；InnoDB；主键 BIGINT UNSIGNED 自增
-- 说明：业务编号（school_no / student_no）用于 CSV 跨表关联，内部关联一律用 id
-- 隔离：主数据表（school / student / plan / qualification / choice）均带
--       data_version，唯一键以它打头。同一年度允许并存多套数据版本（不同
--       data_version 的考生编号可重叠），一次导入 = 一个 data_version；
--       同一 data_version 内所有行的 year 必须一致（导入校验）。
--       运行（admission_run）通过 data_version 指向自己使用的那套主数据。
-- 修订：R1（2026-12-01）按 docs/表结构与接口评审清单.md（REV-DB-01）补齐——
--       admission_log 投档/跳过日志（3.8）、generator_config 生成配置（3.12）、
--       choice 同批同校唯一（4.4）、admission_result.order_no 投档顺序（4.5）、
--       plan 批次与子计划对应 CHECK（4.3）
-- 修订：R2（2026-12-01）主数据表引入 data_version 隔离维度，支持同年度多套
--       数据并存（滑档案例「仅改志愿重跑对照」需要）；admission_run.data_version
--       改 NOT NULL 并加索引。
-- 修订：R3（2026-12-02）按 PR #49 评审意见增加 run_batch 运行内批次执行状态表，
--       作为 REV-DB-01 一票否决项 ⑦（批次顺序不可校验）的落点；批次编排、
--       断点重跑与「跑过但零录取」判定依赖它。
-- =============================================================================

SET NAMES utf8mb4;

-- -----------------------------------------------------------------------------
-- 1. rule_param 年度录取规则默认参数（新建运行表单的默认值 / 联调样例）
--    注意：这不是运行参数的权威来源。每次运行实际的 L / G1 / Δ / 总分上限
--    落在 admission_run 的四个同名列上（DB-01 §1 输入与运行分离）。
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
    data_version  VARCHAR(64)     NOT NULL COMMENT '输入数据版本（五表 SHA-256）：多版本并存时的隔离维度',
    name          VARCHAR(64)     NOT NULL COMMENT '学校名称',
    school_type   ENUM('JUNIOR','SENIOR') NOT NULL COMMENT 'JUNIOR=初中，SENIOR=高中',
    has_batch1    TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '是否有第一批（自主招生）计划',
    has_batch2    TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '是否有第二批（名额分配）计划',
    has_batch3    TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '是否第三批招生高中',
    has_batch4    TINYINT(1)      NOT NULL DEFAULT 0 COMMENT '是否第四批招生高中',
    created_at    DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_school_no (data_version, school_no),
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
    year             SMALLINT UNSIGNED NOT NULL COMMENT '录取年度（同一 data_version 内必须一致）',
    data_version     VARCHAR(64)     NOT NULL COMMENT '输入数据版本（五表 SHA-256）：多版本并存时的隔离维度',
    junior_school_id BIGINT UNSIGNED NOT NULL COMMENT '所属初中',
    total_score      SMALLINT UNSIGNED NOT NULL COMMENT '中考总分',
    tie_seq          INT UNSIGNED    NOT NULL COMMENT '同分序号：越小越优先，同一总分内唯一',
    created_at       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_student_no  (data_version, student_no),
    UNIQUE KEY uk_student_tie (data_version, total_score, tie_seq),
    KEY idx_student_score (data_version, total_score DESC, tie_seq ASC),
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
    data_version     VARCHAR(64)     NOT NULL COMMENT '输入数据版本（隔离维度）',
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
    UNIQUE KEY uk_plan (data_version, school_id, batch, category, junior_key),
    KEY idx_plan_batch (data_version, batch, school_id),
    KEY idx_plan_junior (junior_school_id),
    CONSTRAINT fk_plan_school FOREIGN KEY (school_id) REFERENCES school (id),
    CONSTRAINT fk_plan_junior FOREIGN KEY (junior_school_id) REFERENCES school (id),
    CONSTRAINT chk_plan_batch    CHECK (batch BETWEEN 1 AND 4),
    CONSTRAINT chk_plan_capacity CHECK (capacity >= 0),
    CONSTRAINT chk_plan_line     CHECK (
        (batch IN (1, 2) AND control_line IS NOT NULL) OR
        (batch IN (3, 4) AND control_line IS NULL)
    ),
    CONSTRAINT chk_plan_junior   CHECK (
        (batch = 2 AND junior_school_id IS NOT NULL) OR
        (batch <> 2 AND junior_school_id IS NULL)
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
    data_version VARCHAR(64)    NOT NULL COMMENT '输入数据版本（隔离维度）',
    school_id   BIGINT UNSIGNED NOT NULL COMMENT '具备自主招生资格的高中',
    student_id  BIGINT UNSIGNED NOT NULL,
    exam_rank   INT UNSIGNED    NOT NULL COMMENT '校内考核排名，越小越优先',
    created_at  DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_qual_student (data_version, school_id, student_id),
    UNIQUE KEY uk_qual_rank    (data_version, school_id, exam_rank),
    KEY idx_qual_student (student_id),
    CONSTRAINT fk_qual_school  FOREIGN KEY (school_id)  REFERENCES school (id),
    CONSTRAINT fk_qual_student FOREIGN KEY (student_id) REFERENCES student (id),
    CONSTRAINT chk_qual_rank CHECK (exam_rank > 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '自主招生资格名单';

-- -----------------------------------------------------------------------------
-- 6. choice 志愿
--    uk_choice：同一考生同一批次志愿序号不重复（V-04 / DEC-06）
--    uk_choice_school：同批次不重复填同一高中（REV-DB-01 §4.4 双唯一）
--    chk_choice_seq：批次志愿上限 1 / 3 / 6 / 6
--    只存 target_school_id，不存解析后的 plan_id：子计划解析在投档运行时进行，
--    解析结果不落库（DEC-D2-02 / Q6，2026-12-01 华杰在 PR #52 定稿）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS choice (
    id               BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    year             SMALLINT UNSIGNED NOT NULL,
    data_version     VARCHAR(64)     NOT NULL COMMENT '输入数据版本（隔离维度）',
    student_id       BIGINT UNSIGNED NOT NULL,
    batch            TINYINT UNSIGNED NOT NULL,
    seq              TINYINT UNSIGNED NOT NULL COMMENT '志愿序号，从 1 连续不重复',
    target_school_id BIGINT UNSIGNED NOT NULL COMMENT '目标高中（导入原始输入）',
    created_at       DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_choice (data_version, student_id, batch, seq),
    UNIQUE KEY uk_choice_school (data_version, student_id, batch, target_school_id),
    KEY idx_choice_target (data_version, batch, target_school_id),
    CONSTRAINT fk_choice_student FOREIGN KEY (student_id)       REFERENCES student (id),
    CONSTRAINT fk_choice_school  FOREIGN KEY (target_school_id) REFERENCES school (id),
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
--    运行参数：L / G1 / Δ / 总分上限在 POST /runs 时传入并落本表（DB-01 §1
--    「输入与运行分离」，2026-12-01 华杰在 PR #52 定稿）；rule_param 仅作默认模板
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS admission_run (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    year        SMALLINT UNSIGNED NOT NULL,
    mode        ENUM('FULL', 'BATCH') NOT NULL DEFAULT 'FULL' COMMENT 'FULL=完整四批；BATCH=单批执行',
    batch       TINYINT UNSIGNED NULL COMMENT 'BATCH 模式下执行的批次',
    status      ENUM('RUNNING', 'FINISHED', 'FAILED') NOT NULL DEFAULT 'RUNNING',
    data_version VARCHAR(64) NOT NULL COMMENT '输入数据版本（五表 SHA-256）：指向本次运行使用的主数据版本',
    l_min       SMALLINT UNSIGNED NOT NULL COMMENT '本次运行使用的最低控制线 L',
    g1          SMALLINT UNSIGNED NOT NULL COMMENT '本次运行使用的第一梯度线 G1',
    delta       SMALLINT UNSIGNED NOT NULL COMMENT '本次运行使用的梯度间隔 Δ',
    score_max   SMALLINT UNSIGNED NOT NULL COMMENT '本次运行使用的总分上限',
    params_json JSON NULL COMMENT '其它预留扩展参数（可为空）',
    started_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    finished_at DATETIME NULL,
    PRIMARY KEY (id),
    KEY idx_run_year (year, status),
    KEY idx_run_version (data_version),
    CONSTRAINT chk_run_mode   CHECK (mode IN ('FULL', 'BATCH')),
    CONSTRAINT chk_run_batch  CHECK (mode = 'FULL' OR batch BETWEEN 1 AND 4),
    CONSTRAINT chk_run_params CHECK (g1 >= l_min AND delta > 0 AND score_max >= g1)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '投档运行（快照）';

-- -----------------------------------------------------------------------------
-- 8. run_batch 运行内批次执行状态（REV-DB-01 一票否决项 ⑦ 的落点）
--    用途：记录本次运行中每个批次是否执行、何时开始与结束。
--    FULL 模式：1..4 四行；BATCH 模式：只写被执行的批次行。
--    必要性：仅靠 transfer_log 与 plan 的批次列无法表达「批次执行顺序」；
--    批次编排、断点重跑与「跑过但零录取」的判定都依赖本表。
--    失败处理：批次失败时整批回滚并把该行恢复为 PENDING，不引入 FAILED 值。
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS run_batch (
    run_id      BIGINT UNSIGNED NOT NULL,
    batch       TINYINT UNSIGNED NOT NULL COMMENT '批次号 1..4',
    status      ENUM('PENDING', 'RUNNING', 'DONE') NOT NULL DEFAULT 'PENDING',
    started_at  DATETIME NULL COMMENT '开始执行时间',
    finished_at DATETIME NULL COMMENT '执行完成时间',
    PRIMARY KEY (run_id, batch),
    KEY idx_rb_status (run_id, status),
    CONSTRAINT fk_rb_run FOREIGN KEY (run_id) REFERENCES admission_run (id),
    CONSTRAINT chk_rb_batch CHECK (batch BETWEEN 1 AND 4),
    CONSTRAINT chk_rb_time  CHECK (
        (status = 'PENDING' AND started_at IS NULL AND finished_at IS NULL) OR
        (status = 'RUNNING' AND started_at IS NOT NULL AND finished_at IS NULL) OR
        (status = 'DONE'    AND started_at IS NOT NULL AND finished_at IS NOT NULL)
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '运行内批次执行状态';

-- -----------------------------------------------------------------------------
-- 9. run_student_status 考生在本次运行中的录取状态（冗余，RD-01）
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
-- 10. admission_result 录取明细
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
    order_no     INT UNSIGNED NOT NULL COMMENT '投档顺序：同一运行内单调递增，即实际录取顺序',
    score        SMALLINT UNSIGNED NOT NULL COMMENT '录取时总分（快照）',
    tie_seq      INT UNSIGNED NOT NULL COMMENT '录取时同分序号（快照）',
    admitted_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_result_student (run_id, student_id),
    UNIQUE KEY uk_result_order (run_id, plan_id, order_no),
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
-- 11. plan_balance 计划余额（冗余，RD-02）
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
-- 12. transfer_log 结转流水（RD-03）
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

-- -----------------------------------------------------------------------------
-- 13. admission_log 投档与跳过日志（REV-DB-01 §3.8）
--     用途：回答「为什么没被录取」——低于控制线 / 名额已满 / 无自招资格 /
--           前批已录取 / 无对应子计划 / 志愿无效 / 无志愿
--     与 admission_result 的区别：result 只记成功的，log 记过程（含跳过与拒绝）
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS admission_log (
    id          BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    run_id      BIGINT UNSIGNED NOT NULL,
    student_id  BIGINT UNSIGNED NOT NULL,
    batch       TINYINT UNSIGNED NOT NULL,
    plan_id     BIGINT UNSIGNED NULL COMMENT '涉及的计划；志愿无法解析时为 NULL',
    school_id   BIGINT UNSIGNED NOT NULL COMMENT '目标高中',
    choice_id   BIGINT UNSIGNED NULL,
    choice_seq  TINYINT UNSIGNED NULL,
    outcome     ENUM('ADMITTED', 'SKIPPED', 'REJECTED') NOT NULL
                COMMENT 'ADMITTED=录取；SKIPPED=轮次跳过；REJECTED=命中拒绝原因',
    reason_code ENUM('ADMITTED', 'BELOW_LINE', 'QUOTA_FULL', 'NO_QUALIFICATION',
                     'ALREADY_ADMITTED', 'NO_SUB_PLAN', 'INVALID_CHOICE', 'NO_VOLUNTEER')
                NOT NULL,
    remain_at   INT UNSIGNED NULL COMMENT '判定时该计划剩余名额（快照）',
    created_at  DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_log_batch   (run_id, batch, plan_id),
    KEY idx_log_student (run_id, student_id),
    CONSTRAINT fk_log_run     FOREIGN KEY (run_id)     REFERENCES admission_run (id),
    CONSTRAINT fk_log_student FOREIGN KEY (student_id) REFERENCES student (id),
    CONSTRAINT fk_log_plan    FOREIGN KEY (plan_id)    REFERENCES plan (id),
    CONSTRAINT fk_log_school  FOREIGN KEY (school_id)  REFERENCES school (id),
    CONSTRAINT fk_log_choice  FOREIGN KEY (choice_id)  REFERENCES choice (id),
    CONSTRAINT chk_log_reason CHECK (
        (outcome = 'ADMITTED' AND reason_code = 'ADMITTED') OR
        (outcome <> 'ADMITTED' AND reason_code <> 'ADMITTED')
    )
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '投档与跳过日志（未录取原因）';

-- -----------------------------------------------------------------------------
-- 14. generator_config 数据生成配置（REV-DB-01 §3.12，第 4 周生成器用）
--     uk_gen_version：同 data_version 下同种子同版本视为一次生成记录
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS generator_config (
    id                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    data_version      VARCHAR(64) NOT NULL COMMENT '生成的数据版本，与 admission_run.data_version 对应',
    seed              BIGINT UNSIGNED NOT NULL COMMENT '随机种子：同种子同参数可复现',
    generator_version VARCHAR(32) NOT NULL COMMENT '生成器版本号',
    params_json       JSON NOT NULL COMMENT '生成参数（学校数、考生数、分数分布、计划规模等）',
    created_at        DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_gen_version (data_version, seed, generator_version)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '数据生成配置（可复现）';
