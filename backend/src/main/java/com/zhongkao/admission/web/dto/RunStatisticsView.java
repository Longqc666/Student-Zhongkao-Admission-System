package com.zhongkao.admission.web.dto;

import java.util.List;

public record RunStatisticsView(long totalStudents, List<PlanStatistic> plans, List<ScoreCount> scores) {
    public record PlanStatistic(
            String planCode, String schoolCode, String schoolName, int batch,
            int quota, int admittedCount, Integer minScore, LastStudent lastStudent
    ) {}

    public record LastStudent(String studentCode, int score, int seq, int tieNo) {}

    public record ScoreCount(int score, long count) {}
}
