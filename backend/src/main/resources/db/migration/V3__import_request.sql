-- -----------------------------------------------------------------------------
-- V3：导入请求幂等表。#22 约定同一个 importRequestId 重复提交相同内容返回原结果，
-- 同一 ID 换内容返回 409 IMPORT_IDEMPOTENCY_CONFLICT。
-- 该表只服务导入接口，不参与投档规则，不影响 #49 的 14 张业务表。
-- -----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS import_request (
    request_id    VARCHAR(64)  NOT NULL COMMENT '调用方传入的 importRequestId',
    content_hash  VARCHAR(64)  NOT NULL COMMENT '六个 CSV 文件内容的 SHA-256',
    data_version  VARCHAR(64)  NOT NULL COMMENT '导入成功后的数据版本',
    row_count     INT UNSIGNED NOT NULL DEFAULT 0,
    warning_count INT UNSIGNED NOT NULL DEFAULT 0,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (request_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci
  COMMENT = '导入请求幂等记录';
