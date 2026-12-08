package com.zhongkao.admission.domain.sort;

import com.zhongkao.admission.domain.dto.CandidateView;

import java.util.Comparator;

public final class CandidateComparator {

    public static final Comparator<CandidateView> SCORE_DESC_TIE_ASC =
            Comparator.comparingInt(CandidateView::totalScore).reversed()
                    .thenComparingInt(CandidateView::tieSeq)
                    .thenComparingLong(CandidateView::studentId);

    /** First batch only. Callers filter candidates without a qualification rank first. */
    public static final Comparator<CandidateView> EXAM_RANK_ASC =
            Comparator.comparingInt(CandidateView::examRank)
                    .thenComparingLong(CandidateView::studentId);

    private CandidateComparator() {
    }
}
