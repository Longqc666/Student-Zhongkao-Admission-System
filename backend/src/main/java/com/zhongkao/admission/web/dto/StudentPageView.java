package com.zhongkao.admission.web.dto;

import java.util.List;

/**
 * 结果查询分页响应：{@code content} 为当前页考生，统计字段为本次运行整体口径，
 * {@code filteredTotal} 为应用关键词与批次筛选后的总条数。
 */
public record StudentPageView(
        List<StudentStatusView> content,
        int page,
        int size,
        long filteredTotal,
        long totalStudents,
        long admittedCount,
        long unadmittedCount
) {
}
