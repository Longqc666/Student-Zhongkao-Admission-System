package com.zhongkao.admission.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 投档候选视图：只包含某批次有志愿、尚未录取的考生。
 * 志愿按 seq 升序预排序；同分/排名数据只读。
 */
public final class Candidate {
    private final Student student;
    private final Map<Integer, List<Volunteer>> volunteersByBatch;
    private final Set<Long> qualifiedSchoolIds;
    private final Map<Long, Integer> examRanks;

    public Candidate(Student student,
                     Map<Integer, List<Volunteer>> volunteersByBatch,
                     Set<Long> qualifiedSchoolIds,
                     Map<Long, Integer> examRanks) {
        this.student = student;
        this.volunteersByBatch = new HashMap<>();
        for (Map.Entry<Integer, List<Volunteer>> entry : volunteersByBatch.entrySet()) {
            List<Volunteer> copy = new ArrayList<>(entry.getValue());
            copy.sort(Comparator.comparingInt(Volunteer::seq));
            this.volunteersByBatch.put(entry.getKey(), List.copyOf(copy));
        }
        this.qualifiedSchoolIds = Set.copyOf(qualifiedSchoolIds);
        this.examRanks = Map.copyOf(examRanks);
    }

    public Student student() {
        return student;
    }

    public long id() {
        return student.id();
    }

    public int score() {
        return student.totalScore();
    }

    public int tieNo() {
        return student.tieNo();
    }

    public long juniorId() {
        return student.juniorId();
    }

    public Volunteer volunteer(int batch, int seq) {
        for (Volunteer volunteer : volunteersByBatch.getOrDefault(batch, Collections.emptyList())) {
            if (volunteer.seq() == seq) {
                return volunteer;
            }
        }
        return null;
    }

    public List<Volunteer> volunteers(int batch) {
        return volunteersByBatch.getOrDefault(batch, Collections.emptyList());
    }

    public boolean hasVolunteer(int batch) {
        return !volunteers(batch).isEmpty();
    }

    public boolean qualified(long schoolId) {
        return qualifiedSchoolIds.contains(schoolId);
    }

    public int examRank(long schoolId) {
        Integer rank = examRanks.get(schoolId);
        return rank == null ? Integer.MAX_VALUE : rank;
    }

    public static Set<Long> emptySet() {
        return new HashSet<>();
    }
}
