package com.zhongkao.admission.web.dto;

/** 一名考生在本次运行中的录取状态；未录取时批次、学校、计划与志愿序号为空。 */
public record StudentStatusView(
        String studentCode,
        String name,
        String juniorCode,
        int totalScore,
        int tieNo,
        boolean admitted,
        Integer batch,
        String schoolCode,
        String schoolName,
        String planCode,
        Integer choiceSeq
) {
}
