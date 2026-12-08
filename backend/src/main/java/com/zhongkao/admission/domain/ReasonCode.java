package com.zhongkao.admission.domain;

/**
 * 未录取原因，与 #49 V1 的 {@code admission_log.reason_code} 对齐。
 */
public enum ReasonCode {
    BELOW_LINE,
    NO_SUB_PLAN,
    QUOTA_FULL,
    ALREADY_ADMITTED,
    NO_VOLUNTEER,
    NO_QUALIFICATION,
    INVALID_CHOICE
}
