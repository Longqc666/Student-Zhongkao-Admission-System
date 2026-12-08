package com.zhongkao.admission.web;

import com.zhongkao.admission.service.ImportService;
import com.zhongkao.admission.web.dto.ImportRequest;
import com.zhongkao.admission.web.dto.ImportResult;
import com.zhongkao.admission.web.dto.ValidationResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/imports")
public class ImportController {
    private final ImportService importService;

    public ImportController(ImportService importService) {
        this.importService = importService;
    }

    @PostMapping(value = "/validate", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ValidationResponse validate(@RequestBody ImportRequest request) {
        return importService.validate(request);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ImportResult imports(@RequestBody ImportRequest request) {
        return importService.importData(request);
    }
}
