package com.zhongkao.admission.domain.dto;

public record CandidateView(long studentId, long juniorSchoolId, int totalScore, int tieSeq,
                            boolean admitted, Integer examRank) {

    public CandidateView {
        if (totalScore < 0 || tieSeq <= 0) {
            throw new IllegalArgumentException("Score must be non-negative and tie sequence must be positive");
        }
    }
}
