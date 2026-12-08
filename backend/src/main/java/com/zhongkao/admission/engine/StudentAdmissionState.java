package com.zhongkao.admission.engine;

public final class StudentAdmissionState {
    private final long studentId;
    private boolean admitted;
    private Integer batch;
    private Long schoolId;
    private Long planId;

    public StudentAdmissionState(long studentId) {
        this.studentId = studentId;
    }

    public StudentAdmissionState(long studentId, boolean admitted, Integer batch, Long schoolId, Long planId) {
        this.studentId = studentId;
        this.admitted = admitted;
        this.batch = batch;
        this.schoolId = schoolId;
        this.planId = planId;
    }

    public long studentId() {
        return studentId;
    }

    public boolean admitted() {
        return admitted;
    }

    public Integer batch() {
        return batch;
    }

    public Long schoolId() {
        return schoolId;
    }

    public Long planId() {
        return planId;
    }

    public void markAdmitted(int batch, long schoolId, long planId) {
        if (admitted) {
            throw new IllegalStateException("考生已录取: " + studentId);
        }
        this.admitted = true;
        this.batch = batch;
        this.schoolId = schoolId;
        this.planId = planId;
    }
}
