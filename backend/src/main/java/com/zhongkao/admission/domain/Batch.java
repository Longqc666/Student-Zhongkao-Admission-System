package com.zhongkao.admission.domain;

public enum Batch {
    FIRST(1, 1),
    SECOND(2, 3),
    THIRD(3, 6),
    FOURTH(4, 6);

    private final int code;
    private final int volunteerLimit;

    Batch(int code, int volunteerLimit) {
        this.code = code;
        this.volunteerLimit = volunteerLimit;
    }

    public int code() {
        return code;
    }

    public int volunteerLimit() {
        return volunteerLimit;
    }

    public static Batch of(int code) {
        for (Batch batch : values()) {
            if (batch.code == code) {
                return batch;
            }
        }
        throw new IllegalArgumentException("未知批次: " + code);
    }
}
