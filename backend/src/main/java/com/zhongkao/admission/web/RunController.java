package com.zhongkao.admission.web;

import com.zhongkao.admission.service.RunService;
import com.zhongkao.admission.web.dto.AdmissionView;
import com.zhongkao.admission.web.dto.AdmissionLogView;
import com.zhongkao.admission.web.dto.BalanceView;
import com.zhongkao.admission.web.dto.CreateRunRequest;
import com.zhongkao.admission.web.dto.ExecuteRequest;
import com.zhongkao.admission.web.dto.ReconcileResponse;
import com.zhongkao.admission.web.dto.RunView;
import com.zhongkao.admission.web.dto.RunStatisticsView;
import com.zhongkao.admission.web.dto.StudentPageView;
import com.zhongkao.admission.web.dto.StudentStatusView;
import com.zhongkao.admission.web.dto.TransferView;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

import java.util.List;

@RestController
@RequestMapping("/api/v1/runs")
public class RunController {
    private final RunService runService;

    public RunController(RunService runService) {
        this.runService = runService;
    }

    @PostMapping
    public RunView create(@RequestBody CreateRunRequest request) {
        return runService.createRun(request);
    }

    @PostMapping("/{runCode}/execute")
    public RunView execute(@PathVariable String runCode, @RequestBody(required = false) ExecuteRequest request) {
        return runService.execute(runCode, request);
    }

    @GetMapping("/{runCode}")
    public RunView get(@PathVariable String runCode) {
        return runService.getRun(runCode);
    }

    @GetMapping("/{runCode}/admissions")
    public List<AdmissionView> admissions(@PathVariable String runCode,
                                          @RequestParam(required = false) Integer batch) {
        return runService.admissions(runCode, batch);
    }


    @GetMapping(value = "/{runCode}/admissions/export", produces = "text/csv;charset=UTF-8")
    public void exportAdmissions(@PathVariable String runCode, HttpServletResponse response) throws IOException {
        response.setContentType("text/csv;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"admissions-" + runCode + ".csv\"");
        try (Writer writer = new OutputStreamWriter(response.getOutputStream(), StandardCharsets.UTF_8)) {
            runService.exportAdmissions(runCode, writer);
        }
    }
    @GetMapping("/{runCode}/students")
    public List<StudentStatusView> students(@PathVariable String runCode) {
        return runService.students(runCode);
    }

    @GetMapping("/{runCode}/students/page")
    public StudentPageView studentsPage(@PathVariable String runCode,
                                        @RequestParam(required = false) Integer page,
                                        @RequestParam(required = false) Integer size,
                                        @RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) String batch) {
        return runService.studentsPage(runCode, page, size, keyword, batch);
    }

    @GetMapping("/{runCode}/statistics")
    public RunStatisticsView statistics(@PathVariable String runCode) {
        return runService.statistics(runCode);
    }

    @GetMapping("/{runCode}/balances")
    public List<BalanceView> balances(@PathVariable String runCode) {
        return runService.balances(runCode);
    }

    @GetMapping("/{runCode}/students/{studentCode}/admission-logs")
    public List<AdmissionLogView> admissionLogs(@PathVariable String runCode, @PathVariable String studentCode) {
        return runService.admissionLogs(runCode, studentCode);
    }

    @GetMapping("/{runCode}/plans/{planCode}/balance")
    public List<BalanceView> planBalance(@PathVariable String runCode, @PathVariable String planCode) {
        return runService.balances(runCode).stream()
                .filter(balance -> planCode.equals(balance.planCode()))
                .toList();
    }

    @GetMapping("/{runCode}/transfers")
    public List<TransferView> transfers(@PathVariable String runCode) {
        return runService.transfers(runCode);
    }

    @GetMapping("/{runCode}/reconcile")
    public ReconcileResponse reconcile(@PathVariable String runCode) {
        return runService.reconcile(runCode);
    }
}
