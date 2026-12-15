package com.zhongkao.admission.engine;

import com.zhongkao.admission.domain.Candidate;
import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.Qualification;
import com.zhongkao.admission.domain.ReasonCode;
import com.zhongkao.admission.domain.Student;
import com.zhongkao.admission.domain.Volunteer;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CandidateFactory {
    private CandidateFactory() {
    }

    public static List<Candidate> build(Dataset dataset, RunState state, int batch, int year) {
        Map<Long, Set<Long>> qualifiedByStudent = new HashMap<>();
        Map<Long, Map<Long, Integer>> ranksByStudent = new HashMap<>();
        for (Qualification qualification : dataset.qualifications()) {
            if (qualification.qualified()) {
                qualifiedByStudent
                        .computeIfAbsent(qualification.studentId(), key -> new HashSet<>())
                        .add(qualification.schoolId());
                if (qualification.examRank() != null) {
                    ranksByStudent
                            .computeIfAbsent(qualification.studentId(), key -> new HashMap<>())
                            .put(qualification.schoolId(), qualification.examRank());
                }
            }
        }

        List<Candidate> candidates = new ArrayList<>();
        for (Student student : dataset.students()) {
            List<Volunteer> volunteers = dataset.volunteers(student.id(), batch).stream()
                    .filter(v -> v.year() == year)
                    .toList();
            if (state.isAdmitted(student.id())) {
                if (!volunteers.isEmpty()) {
                    state.skipStudent(student.id(), batch, ReasonCode.ALREADY_ADMITTED);
                }
                continue;
            }
            if (volunteers.isEmpty()) {
                state.skipStudent(student.id(), batch, ReasonCode.NO_VOLUNTEER);
                continue;
            }
            Map<Integer, List<Volunteer>> byBatch = new HashMap<>();
            byBatch.put(batch, volunteers);
            candidates.add(new Candidate(
                    student,
                    byBatch,
                    qualifiedByStudent.getOrDefault(student.id(), Set.of()),
                    ranksByStudent.getOrDefault(student.id(), Map.of())
            ));
        }
        candidates.sort(Comparator.comparingLong(Candidate::id));
        return candidates;
    }
}
