package com.zhongkao.admission.web;

import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.RunParams;
import com.zhongkao.admission.repository.DatasetRepository;
import com.zhongkao.admission.support.Exceptions;
import com.zhongkao.admission.web.dto.DatasetView;
import com.zhongkao.admission.web.dto.HighSchoolDto;
import com.zhongkao.admission.web.dto.ImportRequest;
import com.zhongkao.admission.web.dto.JuniorSchoolDto;
import com.zhongkao.admission.web.dto.PlanDto;
import com.zhongkao.admission.web.dto.QualificationDto;
import com.zhongkao.admission.web.dto.StudentDto;
import com.zhongkao.admission.web.dto.VolunteerDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/datasets")
public class DatasetController {
    private final DatasetRepository datasetRepository;

    public DatasetController(DatasetRepository datasetRepository) {
        this.datasetRepository = datasetRepository;
    }

    @GetMapping
    public List<DatasetView> list() {
        return datasetRepository.listVersions();
    }

    /** 将已保存的主数据载入编辑草稿，引用使用业务编号。运行参数由操作者单独确认。 */
    @GetMapping("/{dataVersion}/draft")
    public ImportRequest draft(@PathVariable String dataVersion) {
        if (!datasetRepository.exists(dataVersion)) {
            throw Exceptions.notFound("数据版本不存在");
        }
        Dataset data = datasetRepository.load(dataVersion);
        RunParams defaults = RunParams.of(null, null, null, null);
        return new ImportRequest("MANUAL", data.year(), defaults.g1(), defaults.delta(),
                defaults.l(), defaults.maxScore(),
                data.highSchools().stream().map(s -> new HighSchoolDto(s.code(), s.name(),
                        s.type(), s.admitBatch(), s.totalPlan(), s.selfEnrollQualified())).toList(),
                data.juniorSchools().stream().map(s -> new JuniorSchoolDto(s.code(), s.name())).toList(),
                data.students().stream().map(s -> new StudentDto(s.code(), s.name(),
                        data.juniorSchool(s.juniorId()).code(), s.totalScore(), s.tieNo())).toList(),
                data.plans().stream().map(p -> new PlanDto(
                        p.code() == null || p.code().isBlank() ? "P-" + p.id() : p.code(), p.year(),
                        data.highSchool(p.schoolId()).code(), p.batch(), p.category().name(),
                        p.juniorId() == null ? null : data.juniorSchool(p.juniorId()).code(),
                        p.initialQuota(), p.controlLine())).toList(),
                data.qualifications().stream().map(q -> new QualificationDto(
                        data.highSchool(q.schoolId()).code(), data.student(q.studentId()).code(),
                        q.qualified(), q.examRank())).toList(),
                data.volunteers().stream().map(v -> new VolunteerDto(data.student(v.studentId()).code(),
                        v.year(), v.batch(), v.seq(), data.highSchool(v.schoolId()).code())).toList());
    }
}
