package com.zhongkao.admission;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhongkao.admission.service.ImportService;
import com.zhongkao.admission.service.RunService;
import com.zhongkao.admission.web.dto.AdmissionView;
import com.zhongkao.admission.web.dto.CreateRunRequest;
import com.zhongkao.admission.web.dto.ExecuteRequest;
import com.zhongkao.admission.web.dto.ImportRequest;
import com.zhongkao.admission.web.dto.RunView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 录取明细 CSV 流式导出：顺序、行数与录取列表一致。 */
@SpringBootTest
@AutoConfigureMockMvc
class ExportIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ImportService imports;
    @Autowired RunService runs;

    @Test
    void admissionsCsvHasBomHeaderAndMatchesAdmissionsInOrder() throws Exception {
        ImportRequest request;
        try (InputStream input = getClass().getResourceAsStream("/s1.json")) {
            assertThat(input).isNotNull();
            request = json.readValue(input, ImportRequest.class);
        }
        String version = imports.importData(request).dataVersion();
        RunView run = runs.createRun(new CreateRunRequest(version, 2026, 720, 40, 600, 810, 2, true));
        runs.execute(run.runCode(), new ExecuteRequest("all"));

        var response = mvc.perform(get("/api/v1/runs/{runCode}/admissions/export", run.runCode()))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "text/csv;charset=UTF-8"))
                .andReturn().getResponse();
        assertThat(response.getHeader("Content-Disposition"))
                .contains("attachment").contains("admissions-" + run.runCode() + ".csv");

        String text = new String(response.getContentAsByteArray(), StandardCharsets.UTF_8);
        assertThat(text).startsWith("\uFEFF录取顺序,考生编号,姓名,总分,同分序号,批次,志愿序号,学校编号,学校名称,计划编号\r\n");
        String[] lines = text.split("\r\n");
        List<AdmissionView> admissions = runs.admissions(run.runCode(), null);
        assertThat(lines).hasSize(admissions.size() + 1);
        for (int i = 0; i < admissions.size(); i++) {
            assertThat(lines[i + 1].split(",", -1)[0]).isEqualTo(String.valueOf(admissions.get(i).orderNo()));
            assertThat(lines[i + 1]).contains(admissions.get(i).studentCode());
        }
    }
}
