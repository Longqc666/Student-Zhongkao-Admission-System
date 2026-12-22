-- 支持按数据版本和考生主键顺序读取结果查询页。
CREATE INDEX idx_student_version_id ON student (data_version, id);
