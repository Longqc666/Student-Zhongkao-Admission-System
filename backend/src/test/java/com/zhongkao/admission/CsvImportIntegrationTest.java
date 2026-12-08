package com.zhongkao.admission;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * #22 联调用例：只校验、正式导入、同 ID 重复导入、同 ID 换内容 409。
 * 直接用 docs/testdata/S1 的六个 CSV，和后端联调时跑的输入一致。
 */
@SpringBootTest
@AutoConfigureMockMvc
class CsvImportIntegrationTest {
    private static final List<String> FILES = List.of(
            "school.csv", "student.csv", "plan.csv", "qualification.csv", "choice.csv", "rule_param.csv");

    @Autowired
    MockMvc mvc;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void S1_csv_validate_import_and_repeat() throws Exception {
        String requestId = "s1-csv-test-001";

        mvc.perform(withFiles(multipart("/api/v1/imports/validate"), null)
                        .param("importRequestId", requestId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.dryRun").value(true));

        MvcResult imported = mvc.perform(withFiles(multipart("/api/v1/imports"), null)
                        .param("importRequestId", requestId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.datasetId").isNotEmpty())
                .andReturn();
        String body = imported.getResponse().getContentAsString();
        String dataVersion = body.replaceAll(".*\"datasetId\"\\s*:\\s*\"([^\"]+)\".*", "$1");
        assertThat(dataVersion).hasSize(64).matches("[0-9a-f]+");

        Integer schools = jdbc.queryForObject(
                "SELECT COUNT(*) FROM school WHERE data_version = ?", Integer.class, dataVersion);
        Integer students = jdbc.queryForObject(
                "SELECT COUNT(*) FROM student WHERE data_version = ?", Integer.class, dataVersion);
        Integer plans = jdbc.queryForObject(
                "SELECT COUNT(*) FROM plan WHERE data_version = ?", Integer.class, dataVersion);
        Integer choices = jdbc.queryForObject(
                "SELECT COUNT(*) FROM choice WHERE data_version = ?", Integer.class, dataVersion);
        assertThat(schools).isEqualTo(4);
        assertThat(students).isEqualTo(5);
        assertThat(plans).isEqualTo(6);
        assertThat(choices).isEqualTo(6);

        // 同 ID + 同内容：返回原版本，不重复写
        mvc.perform(withFiles(multipart("/api/v1/imports"), null)
                        .param("importRequestId", requestId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.datasetId").value(dataVersion));
        Integer again = jdbc.queryForObject(
                "SELECT COUNT(*) FROM student WHERE data_version = ?", Integer.class, dataVersion);
        assertThat(again).isEqualTo(5);

        // 同 ID + 换内容：409
        mvc.perform(withFiles(multipart("/api/v1/imports"),
                        "C99,改过的考生,2026,J-甲,700,9".getBytes())
                        .param("importRequestId", requestId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IMPORT_IDEMPOTENCY_CONFLICT"));
    }

    private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder withFiles(
            org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder builder,
            byte[] studentReplacement) throws Exception {
        for (MockMultipartFile part : files(studentReplacement)) {
            builder.file(part);
        }
        return builder;
    }

    private MockMultipartFile[] files(byte[] studentReplacement) throws Exception {
        MockMultipartFile[] parts = new MockMultipartFile[FILES.size()];
        for (int i = 0; i < FILES.size(); i++) {
            String name = FILES.get(i);
            byte[] content = Files.readAllBytes(Path.of("..", "docs", "testdata", "S1", name));
            if ("student.csv".equals(name) && studentReplacement != null) {
                byte[] header = "student_no,name,year,junior_school_no,total_score,tie_seq\n".getBytes();
                byte[] merged = new byte[header.length + studentReplacement.length + 1];
                System.arraycopy(header, 0, merged, 0, header.length);
                System.arraycopy(studentReplacement, 0, merged, header.length, studentReplacement.length);
                merged[merged.length - 1] = '\n';
                content = merged;
            }
            parts[i] = new MockMultipartFile("files", name, "text/csv", content);
        }
        return parts;
    }
}
