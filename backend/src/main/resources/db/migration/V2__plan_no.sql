-- -----------------------------------------------------------------------------
-- V2：为 plan 补业务编号 plan_no（CSV/界面展示用），不改变 #49 的 14 张表结构。
-- 计划导入时写入；同一 data_version 内唯一。
-- -----------------------------------------------------------------------------
ALTER TABLE plan ADD COLUMN plan_no VARCHAR(32) NULL COMMENT '计划业务编号（导入原始编号）';
CREATE UNIQUE INDEX uk_plan_no ON plan (data_version, plan_no);