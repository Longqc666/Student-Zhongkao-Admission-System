package com.zhongkao.admission.web.dto;

import java.util.List;

public record ImportRequest(
        String source,
        Integer year,
        Integer g1,
        Integer delta,
        Integer l,
        Integer maxScore,
        List<HighSchoolDto> highSchools,
        List<JuniorSchoolDto> juniorSchools,
        List<StudentDto> students,
        List<PlanDto> plans,
        List<QualificationDto> qualifications,
        List<VolunteerDto> volunteers
) {
    public List<HighSchoolDto> highSchoolsOrEmpty() {
        return highSchools == null ? List.of() : highSchools;
    }

    public List<JuniorSchoolDto> juniorSchoolsOrEmpty() {
        return juniorSchools == null ? List.of() : juniorSchools;
    }

    public List<StudentDto> studentsOrEmpty() {
        return students == null ? List.of() : students;
    }

    public List<PlanDto> plansOrEmpty() {
        return plans == null ? List.of() : plans;
    }

    public List<QualificationDto> qualificationsOrEmpty() {
        return qualifications == null ? List.of() : qualifications;
    }

    public List<VolunteerDto> volunteersOrEmpty() {
        return volunteers == null ? List.of() : volunteers;
    }
}
