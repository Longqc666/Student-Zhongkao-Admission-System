-- 保留学校外键，允许没有目标高中的批次级事件。
ALTER TABLE admission_log ALTER COLUMN school_id DROP NOT NULL;
