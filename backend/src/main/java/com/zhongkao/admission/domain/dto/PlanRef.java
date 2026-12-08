package com.zhongkao.admission.domain.dto;

public record PlanRef(long planId, long schoolId, int batch, int capacity, Integer controlLine) {
}
