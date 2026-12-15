package com.zhongkao.admission.web.dto;

public record AdmissionLogView(int batch, Integer choiceSeq, String schoolCode,
                               String reasonCode, Integer remainBefore) {
}
