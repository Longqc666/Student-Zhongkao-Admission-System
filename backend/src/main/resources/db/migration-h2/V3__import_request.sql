-- V3（H2 等价）：导入请求幂等表
CREATE TABLE IF NOT EXISTS import_request (
    request_id    VARCHAR(64)  NOT NULL,
    content_hash  VARCHAR(64)  NOT NULL,
    data_version  VARCHAR(64)  NOT NULL,
    row_count     INT          NOT NULL DEFAULT 0,
    warning_count INT          NOT NULL DEFAULT 0,
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (request_id)
);
