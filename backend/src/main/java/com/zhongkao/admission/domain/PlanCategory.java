package com.zhongkao.admission.domain;

public enum PlanCategory {
    SELF_ENROLL("自主招生", 1),
    QUOTA("名额分配", 2),
    UNIFIED("统招", 0);

    private final String label;
    private final int fixedBatch;

    PlanCategory(String label, int fixedBatch) {
        this.label = label;
        this.fixedBatch = fixedBatch;
    }

    public String label() {
        return label;
    }

    public int fixedBatch() {
        return fixedBatch;
    }

    public boolean matches(int batch) {
        if (this == UNIFIED) {
            return batch == 3 || batch == 4;
        }
        return fixedBatch == batch;
    }

    public static PlanCategory ofLabel(String label) {
        for (PlanCategory category : values()) {
            if (category.label.equals(label)) {
                return category;
            }
        }
        throw new IllegalArgumentException("未知计划类别: " + label);
    }
}
