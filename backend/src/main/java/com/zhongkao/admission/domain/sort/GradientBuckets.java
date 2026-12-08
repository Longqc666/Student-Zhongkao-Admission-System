package com.zhongkao.admission.domain.sort;

import com.zhongkao.admission.domain.dto.CandidateView;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.NavigableSet;
import java.util.TreeMap;

public final class GradientBuckets {

    private final NavigableMap<Integer, List<CandidateView>> buckets;
    private final int candidateCount;

    private GradientBuckets(NavigableMap<Integer, List<CandidateView>> buckets, int candidateCount) {
        this.buckets = Collections.unmodifiableNavigableMap(buckets);
        this.candidateCount = candidateCount;
    }

    public static GradientBuckets of(Collection<CandidateView> candidates, GradientLine line) {
        Map<Integer, List<CandidateView>> grouped = new HashMap<>();
        int eligibleCount = 0;
        for (CandidateView candidate : candidates) {
            if (candidate.admitted()) {
                continue;
            }
            int gradient = line.bucketOf(candidate.totalScore());
            if (gradient != GradientLine.INELIGIBLE) {
                grouped.computeIfAbsent(gradient, key -> new ArrayList<>()).add(candidate);
                eligibleCount++;
            }
        }

        NavigableMap<Integer, List<CandidateView>> sorted = new TreeMap<>();
        for (var entry : grouped.entrySet()) {
            List<CandidateView> bucket = entry.getValue();
            bucket.sort(CandidateComparator.SCORE_DESC_TIE_ASC);
            sorted.put(entry.getKey(), List.copyOf(bucket));
        }
        return new GradientBuckets(sorted, eligibleCount);
    }

    public List<CandidateView> bucket(int gradient) {
        return buckets.getOrDefault(gradient, List.of());
    }

    public NavigableSet<Integer> gradientsAscending() {
        return buckets.navigableKeySet();
    }

    public int candidateCount() {
        return candidateCount;
    }
}
