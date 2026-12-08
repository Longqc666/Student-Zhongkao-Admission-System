package com.zhongkao.admission.web;

import com.zhongkao.admission.service.CsvImportService;
import com.zhongkao.admission.web.dto.CsvImportResult;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

import java.util.List;

/**
 * docs/接口清单.md §6.3 的 multipart 导入接口；与 JSON 版 {@link ImportController} 并存。
 */
@RestController
@RequestMapping("/api/v1/imports")
public class CsvImportController {
    private final CsvImportService csvImportService;

    public CsvImportController(CsvImportService csvImportService) {
        this.csvImportService = csvImportService;
    }

    @PostMapping(value = "/validate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CsvImportResult> validate(MultipartHttpServletRequest request,
                                                    @RequestParam(name = "importRequestId", required = false)
                                                    String importRequestId) {
        MultipartFile[] files = files(request);
        CsvImportResult result = csvImportService.handle(files, importRequestId, true);
        return ResponseEntity.ok(result);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CsvImportResult> imports(MultipartHttpServletRequest request,
                                                   @RequestParam(name = "importRequestId", required = false)
                                                   String importRequestId) {
        MultipartFile[] files = files(request);
        CsvImportResult result = csvImportService.handle(files, importRequestId, false);
        return ResponseEntity.status(result.success() ? 200 : 422).body(result);
    }

    private MultipartFile[] files(MultipartHttpServletRequest request) {
        List<MultipartFile> files = request.getFiles("files");
        if (files.isEmpty()) {
            files = request.getFiles("files[]");
        }
        return files.toArray(MultipartFile[]::new);
    }
}
