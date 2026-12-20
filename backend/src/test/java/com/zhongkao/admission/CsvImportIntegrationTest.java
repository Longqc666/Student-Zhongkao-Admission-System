package com.zhongkao.admission;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * #22 联调用例：只校验、正式导入、同 ID 重复导入、同 ID 换内容 409，
 * 以及 V-08 二批总额不一致、错误对象的 fileName/row/field。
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
    @Autowired
    ObjectMapper mapper;

    @Test
    void importedVersionCanBeEditedAsDraftWithoutChangingOriginal() throws Exception {
        Map<String, byte[]> s2 = new LinkedHashMap<>();
        for (String name : FILES) {
            s2.put(name, Files.readAllBytes(Path.of("..", "docs", "testdata", "S2", name)));
        }
        MvcResult imported = mvc.perform(withFiles(multipart("/api/v1/imports"), s2)
                        .param("importRequestId", "manual-draft-s2"))
                .andExpect(status().isOk())
                .andReturn();
        String version = mapper.readTree(imported.getResponse().getContentAsByteArray()).get("datasetId").asText();
        MvcResult fetched = mvc.perform(get("/api/v1/datasets/{version}/draft", version))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.students.length()").value(17))
                .andExpect(jsonPath("$.plans.length()").value(8))
                .andExpect(jsonPath("$.qualifications").isNotEmpty())
                .andReturn();
        ObjectNode draft = (ObjectNode) mapper.readTree(fetched.getResponse().getContentAsByteArray());
        mvc.perform(post("/api/v1/imports").contentType(MediaType.APPLICATION_JSON).content(draft.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dataVersion").value(version))
                .andExpect(jsonPath("$.reused").value(true));

        ObjectNode duplicateDraft = draft.deepCopy();
        ObjectNode duplicateSchool = (ObjectNode) duplicateDraft.withArray("juniorSchools").get(0).deepCopy();
        duplicateSchool.put("code", draft.withArray("highSchools").get(0).get("code").asText());
        duplicateDraft.withArray("juniorSchools").add(duplicateSchool);
        ObjectNode duplicatePlan = (ObjectNode) duplicateDraft.withArray("plans").get(0).deepCopy();
        duplicatePlan.put("code", "duplicate-plan");
        duplicateDraft.withArray("plans").add(duplicatePlan);
        MvcResult invalid = mvc.perform(post("/api/v1/imports/validate")
                        .contentType(MediaType.APPLICATION_JSON).content(duplicateDraft.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andReturn();
        String invalidBody = invalid.getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        assertThat(invalidBody).contains("学校编号重复", "招生计划重复");

        ObjectNode student = (ObjectNode) draft.withArray("students").get(0);
        String code = student.get("code").asText();
        String originalName = student.get("name").asText();
        student.put("name", "修改后的考生");
        mvc.perform(post("/api/v1/imports/validate").contentType(MediaType.APPLICATION_JSON).content(draft.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));
        MvcResult saved = mvc.perform(post("/api/v1/imports").contentType(MediaType.APPLICATION_JSON).content(draft.toString()))
                .andExpect(status().isOk())
                .andReturn();
        String editedVersion = mapper.readTree(saved.getResponse().getContentAsByteArray()).get("dataVersion").asText();
        assertThat(editedVersion).isNotEqualTo(version);
        assertThat(jdbc.queryForObject("SELECT name FROM student WHERE data_version=? AND student_no=?",
                String.class, version, code)).isEqualTo(originalName);
        assertThat(jdbc.queryForObject("SELECT name FROM student WHERE data_version=? AND student_no=?",
                String.class, editedVersion, code)).isEqualTo("修改后的考生");
        mvc.perform(get("/api/v1/datasets/{version}/draft", "unknown")).andExpect(status().isNotFound());
    }

    @Test
    void S1_csv_validate_import_and_repeat() throws Exception {
        String requestId = "s1-csv-test-001";

        mvc.perform(withFiles(multipart("/api/v1/imports/validate"), Map.of())
                        .param("importRequestId", requestId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.dryRun").value(true));

        MvcResult imported = mvc.perform(withFiles(multipart("/api/v1/imports"), Map.of())
                        .param("importRequestId", requestId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.datasetId").isNotEmpty())
                .andReturn();
        String dataVersion = imported.getResponse().getContentAsString()
                .replaceAll(".*\"datasetId\"\\s*:\\s*\"([^\"]+)\".*", "$1");
        assertThat(dataVersion).hasSize(64).matches("[0-9a-f]+");

        assertThat(count("school", dataVersion)).isEqualTo(4);
        assertThat(count("student", dataVersion)).isEqualTo(5);
        assertThat(count("plan", dataVersion)).isEqualTo(6);
        assertThat(count("choice", dataVersion)).isEqualTo(6);

        mvc.perform(withFiles(multipart("/api/v1/imports"), Map.of())
                        .param("importRequestId", requestId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.datasetId").value(dataVersion));
        assertThat(count("student", dataVersion)).isEqualTo(5);

        String changedStudent = "student_no,name,year,junior_school_no,total_score,tie_seq\n"
                + "C99,改过的考生,2026,J-甲,700,9\n";
        mvc.perform(withFiles(multipart("/api/v1/imports"), Map.of("student.csv", changedStudent.getBytes()))
                        .param("importRequestId", requestId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IMPORT_IDEMPOTENCY_CONFLICT"));
    }

    @Test
    void V08_二批总额与子计划不一致时拒绝导入并给出定位() throws Exception {
        String original = read("plan.csv");
        String broken = original.replace("2026,S-A,2,QUOTA,3,600,J-乙", "2026,S-A,2,QUOTA,2,600,J-乙");
        assertThat(broken).isNotEqualTo(original);

        int before = jdbc.queryForObject("SELECT COUNT(*) FROM school", Integer.class);

        mvc.perform(withFiles(multipart("/api/v1/imports/validate"), Map.of("plan.csv", broken.getBytes()))
                        .param("importRequestId", "s1-v08-validate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("IMPORT_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].fileName").value("plan.csv"))
                .andExpect(jsonPath("$.errors[0].row").value(2))
                .andExpect(jsonPath("$.errors[0].field").value("capacity"))
                .andExpect(jsonPath("$.errors[0].code").value("V-08"));

        mvc.perform(withFiles(multipart("/api/v1/imports"), Map.of("plan.csv", broken.getBytes()))
                        .param("importRequestId", "s1-v08-import"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("IMPORT_VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].fileName").value("plan.csv"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM school", Integer.class)).isEqualTo(before);
    }

    @Test
    void 非法分数错误带文件名和CSV行号() throws Exception {
        String student = "student_no,name,year,junior_school_no,total_score,tie_seq\n"
                + "C01,甲生一,2026,J-甲,-1,3\n";
        mvc.perform(withFiles(multipart("/api/v1/imports/validate"), Map.of("student.csv", student.getBytes()))
                        .param("importRequestId", "s1-negative-score"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errors[0].fileName").value("student.csv"))
                .andExpect(jsonPath("$.errors[0].row").value(2))
                .andExpect(jsonPath("$.errors[0].field").value("total_score"));
    }

    private int count(String table, String dataVersion) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM " + table + " WHERE data_version = ?", Integer.class, dataVersion);
        return count == null ? 0 : count;
    }

    private MockMultipartHttpServletRequestBuilder withFiles(
            MockMultipartHttpServletRequestBuilder builder, Map<String, byte[]> replacements) throws Exception {
        for (String name : FILES) {
            byte[] content = replacements.containsKey(name)
                    ? replacements.get(name)
                    : Files.readAllBytes(Path.of("..", "docs", "testdata", "S1", name));
            builder.file(new MockMultipartFile("files", name, "text/csv", content));
        }
        return builder;
    }

    private String read(String name) throws Exception {
        return new String(Files.readAllBytes(Path.of("..", "docs", "testdata", "S1", name)),
                java.nio.charset.StandardCharsets.UTF_8);
    }
}
