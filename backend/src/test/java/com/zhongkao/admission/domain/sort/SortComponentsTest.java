package com.zhongkao.admission.domain.sort;

import com.zhongkao.admission.domain.dto.CandidateView;
import com.zhongkao.admission.domain.dto.PlanRef;
import com.zhongkao.admission.domain.dto.RunParams;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SortComponentsTest {

    private static final RunParams PARAMS = new RunParams(2026, 492, 712, 40, 810);

    @ParameterizedTest
    @CsvSource({"713, 1", "712, 1", "711, 2", "672, 2", "671, 3", "632, 3", "631, 4",
            "592, 4", "591, 5", "552, 5", "551, 6", "512, 6", "511, 7", "492, 7", "491, 0"})
    void assignsExactBoundariesToTheHigherGradient(int score, int expectedBucket) {
        assertThat(new GradientLine(PARAMS).bucketOf(score)).isEqualTo(expectedBucket);
    }

    @Test
    void handlesG1EqualToLAndNonDefaultParameters() {
        GradientLine oneBucket = new GradientLine(new RunParams(2026, 600, 600, 30, 810));
        assertThat(oneBucket.lastBucket()).isEqualTo(1);
        assertThat(oneBucket.eligible(599)).isFalse();
        assertThat(oneBucket.bucketOf(600)).isEqualTo(1);

        GradientLine custom = new GradientLine(new RunParams(2026, 590, 740, 25, 810));
        assertThat(custom.bucketOf(715)).isEqualTo(2);
        assertThat(custom.bucketOf(714)).isEqualTo(3);
        assertThat(custom.lastBucket()).isEqualTo(7);
    }

    @Test
    void rejectsInvalidRunParameters() {
        assertThatThrownBy(() -> new RunParams(2026, 600, 599, 40, 810))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RunParams(2026, 600, 720, 0, 810))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RunParams(2026, 600, 720, 40, 719))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RunParams(2026, 0, Integer.MAX_VALUE, 1, Integer.MAX_VALUE))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void sortsByScoreThenTieSequenceThenStudentId() {
        List<CandidateView> candidates = List.of(
                candidate(4, 700, 2, false), candidate(3, 700, 1, false),
                candidate(1, 710, 9, false), candidate(2, 700, 1, false));

        assertThat(candidates.stream().sorted(CandidateComparator.SCORE_DESC_TIE_ASC).toList())
                .extracting(CandidateView::studentId)
                .containsExactly(1L, 2L, 3L, 4L);
    }

    @Test
    void firstBatchSortsByExamRank() {
        List<CandidateView> candidates = List.of(
                new CandidateView(1, 1, 730, 1, false, 2),
                new CandidateView(2, 1, 700, 1, false, 1));

        assertThat(candidates.stream().sorted(CandidateComparator.EXAM_RANK_ASC).toList())
                .extracting(CandidateView::studentId)
                .containsExactly(2L, 1L);
    }

    @Test
    void bucketsExcludeAdmittedAndIneligibleCandidatesAndAreImmutable() {
        List<CandidateView> candidates = List.of(
                candidate(1, 491, 1, false), candidate(2, 690, 2, false),
                candidate(3, 735, 1, true), candidate(4, 712, 1, false),
                candidate(5, 690, 1, false), candidate(6, 492, 1, false));

        GradientBuckets buckets = GradientBuckets.of(candidates, new GradientLine(PARAMS));

        assertThat(buckets.candidateCount()).isEqualTo(4);
        assertThat(buckets.gradientsAscending()).containsExactly(1, 2, 7);
        assertThat(buckets.bucket(2)).extracting(CandidateView::studentId).containsExactly(5L, 2L);
        assertThat(buckets.bucket(3)).isEmpty();
        assertThatThrownBy(() -> buckets.bucket(2).clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> buckets.gradientsAscending().clear())
                .isInstanceOf(UnsupportedOperationException.class);
    }

    @Test
    void appliesPlanControlLinesOnlyInTheFirstTwoBatches() {
        assertThat(BatchPolicy.FIRST.threshold(PARAMS, new PlanRef(1L, 1L, 1, 1, 700))).isEqualTo(700);
        assertThat(BatchPolicy.SECOND.threshold(PARAMS, new PlanRef(2L, 1L, 2, 1, 480))).isEqualTo(492);
        assertThat(BatchPolicy.THIRD.threshold(PARAMS, new PlanRef(3L, 1L, 3, 1, null))).isEqualTo(492);
        assertThat(BatchPolicy.FOURTH.threshold(PARAMS, new PlanRef(4L, 2L, 4, 1, null))).isEqualTo(492);
        assertThatThrownBy(() -> BatchPolicy.SECOND.threshold(PARAMS, new PlanRef(2L, 1L, 2, 1, null)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(BatchPolicy.FIRST.usesGradient()).isFalse();
        assertThat(BatchPolicy.SECOND.isolatedByJunior()).isTrue();
        assertThat(BatchPolicy.THIRD.isolatedByJunior()).isFalse();
        assertThat(BatchPolicy.FOURTH.maxWish()).isEqualTo(6);
    }

    private static CandidateView candidate(long id, int score, int tieSeq, boolean admitted) {
        return new CandidateView(id, 1, score, tieSeq, admitted, null);
    }
}
