package com.zhongkao.admission;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class Case1IntegrationTest {
    private static final Path DATA = Path.of("..", "docs", "testdata", "S3_case1");
    private static final List<String> FILES = List.of(
            "school.csv", "student.csv", "plan.csv", "qualification.csv", "choice.csv", "rule_param.csv");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @Test
    void targetStudentFallsOutOfBatchThreeThenReturnsToBatchThreeAfterSwappingChoices() throws Exception {
        var originalInput = Files.readAllLines(DATA.resolve("choice.csv"), StandardCharsets.UTF_8);
        var adjustedInput = new ArrayList<>(originalInput);
        adjustedInput.replaceAll(row -> switch (row) {
            case "2026,S03,3,1,B" -> "2026,S03,3,1,A";
            case "2026,S03,3,2,A" -> "2026,S03,3,2,B";
            default -> row;
        });
        assertThat(adjustedInput).containsExactlyElementsOf(
                Files.readAllLines(DATA.resolve("choice-adjusted.csv"), StandardCharsets.UTF_8));

        CaseRun original = execute(false);
        CaseRun adjusted = execute(true);
        assertThat(original.id()).isNotEqualTo(adjusted.id());
        assertThat(original.version()).isNotEqualTo(adjusted.version());

        // A：S03 第三批两个志愿均因名额已满落选，第四批以 710 分被丁校录取。
        assertThat(original.admissions()).noneMatch(row -> "S03".equals(row.path("studentCode").asText())
                && row.path("batch").asInt() == 3);
        assertThat(original.admissions()).anyMatch(row -> "S03".equals(row.path("studentCode").asText())
                && row.path("batch").asInt() == 4 && "D".equals(row.path("schoolCode").asText())
                && row.path("score").asInt() == 710);
        assertThat(original.schoolOrder(3, "A")).containsExactly("S04");
        assertThat(original.schoolOrder(3, "B")).containsExactly("S01");
        assertThat(original.schoolOrder(4, "D")).containsExactly("S03");

        // B：只交换 S03 的第三批两个志愿后，S03 在第三批被甲校录取，不再参加第四批。
        assertThat(adjusted.schoolOrder(3, "A")).containsExactly("S03");
        assertThat(adjusted.schoolOrder(3, "B")).containsExactly("S01");
        assertThat(adjusted.schoolOrder(4, "D")).containsExactly("S04");
        assertThat(adjusted.admissions()).anyMatch(row -> "S03".equals(row.path("studentCode").asText())
                && row.path("batch").asInt() == 3 && "A".equals(row.path("schoolCode").asText())
                && row.path("seq").asInt() == 1);
        assertThat(adjusted.admissions()).noneMatch(row -> "S03".equals(row.path("studentCode").asText())
                && row.path("batch").asInt() == 4);

        // 名额与录取约束：两套各录 5 人、无重复、全部计划无余额、对账 0 差异。
        assertThat(original.admissions()).hasSize(5).extracting(row -> row.path("studentCode").asText())
                .doesNotHaveDuplicates();
        assertThat(adjusted.admissions()).hasSize(5).extracting(row -> row.path("studentCode").asText())
                .doesNotHaveDuplicates();
        assertThat(original.balances()).allSatisfy(balance -> assertThat(balance.path("remain").asInt()).isZero());
        assertThat(adjusted.balances()).allSatisfy(balance -> assertThat(balance.path("remain").asInt()).isZero());

        // S03 第三批的两个跳过原因都可以解释：乙校志愿 1、甲校志愿 2 均 QUOTA_FULL。
        JsonNode originalLogs = json.readTree(mvc.perform(get(
                        "/api/v1/runs/{run}/students/S03/admission-logs", original.id()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        List<JsonNode> batchThreeLogs = StreamSupport.stream(originalLogs.spliterator(), false)
                .filter(row -> row.path("batch").asInt() == 3).toList();
        assertThat(batchThreeLogs).hasSize(2);
        assertThat(batchThreeLogs.get(0).path("choiceSeq").asInt()).isEqualTo(1);
        assertThat(batchThreeLogs.get(0).path("schoolCode").asText()).isEqualTo("B");
        assertThat(batchThreeLogs.get(0).path("reasonCode").asText()).isEqualTo("QUOTA_FULL");
        assertThat(batchThreeLogs.get(1).path("choiceSeq").asInt()).isEqualTo(2);
        assertThat(batchThreeLogs.get(1).path("schoolCode").asText()).isEqualTo("A");
        assertThat(batchThreeLogs.get(1).path("reasonCode").asText()).isEqualTo("QUOTA_FULL");
    }

    private CaseRun execute(boolean adjusted) throws Exception {
        var upload = multipart("/api/v1/imports");
        upload.param("importRequestId", adjusted ? "s3-case1-adjusted-test" : "s3-case1-original-test");
        for (String name : FILES) {
            String source = adjusted && "choice.csv".equals(name) ? "choice-adjusted.csv" : name;
            upload.file(new MockMultipartFile("files", name, "text/csv", Files.readAllBytes(DATA.resolve(source))));
        }
        String version = json.readTree(mvc.perform(upload).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true)).andReturn()
                .getResponse().getContentAsString()).path("datasetId").asText();
        String run = json.readTree(mvc.perform(post("/api/v1/runs").contentType("application/json")
                        .content("""
                                {"dataVersion":"%s","year":2026,"g1":720,"delta":40,"l":600,
                                 "maxScore":810,"totalBatches":4,"forceNew":true}
                                """.formatted(version)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .path("runCode").asText();
        mvc.perform(post("/api/v1/runs/{run}/execute", run).contentType("application/json")
                        .content("{\"batch\":\"all\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currentBatch").value(4))
                .andExpect(jsonPath("$.status").value("COMPLETED"));
        mvc.perform(get("/api/v1/runs/{run}/reconcile", run)).andExpect(status().isOk())
                .andExpect(jsonPath("$.issueCount").value(0));
        JsonNode admissions = json.readTree(mvc.perform(get("/api/v1/runs/{run}/admissions", run))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        JsonNode balances = json.readTree(mvc.perform(get("/api/v1/runs/{run}/balances", run))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        return new CaseRun(run, version, admissions, balances);
    }

    private record CaseRun(String id, String version, JsonNode admissions, JsonNode balances) {
        List<String> schoolOrder(int batch, String school) {
            return StreamSupport.stream(admissions.spliterator(), false)
                    .filter(row -> row.path("batch").asInt() == batch && school.equals(row.path("schoolCode").asText()))
                    .map(row -> row.path("studentCode").asText()).toList();
        }
    }
}
