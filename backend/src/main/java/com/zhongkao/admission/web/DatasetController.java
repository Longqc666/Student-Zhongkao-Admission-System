package com.zhongkao.admission.web;

import com.zhongkao.admission.repository.DatasetRepository;
import com.zhongkao.admission.web.dto.DatasetView;
import org.springframework.web.bind.annotation.GetMapping;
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
}
