-- 无志愿、全批最低线和前批已录取属于批次级事件，没有目标高中。
ALTER TABLE admission_log
    DROP FOREIGN KEY fk_log_school,
    MODIFY COLUMN school_id BIGINT UNSIGNED NULL COMMENT '志愿目标高中，批次级事件为 NULL';

ALTER TABLE admission_log
    ADD CONSTRAINT fk_log_target_school FOREIGN KEY (school_id) REFERENCES school (id);
