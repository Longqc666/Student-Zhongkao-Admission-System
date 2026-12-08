package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.ReasonCode;

public record SkipLog(
        long studentId,
        int batch,
        Integer seq,
        Long planId,
        Long schoolId,
        ReasonCode reasonCode,
        Integer remainBefore
) {
}
