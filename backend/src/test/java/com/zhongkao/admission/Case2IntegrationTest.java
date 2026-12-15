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
class Case2IntegrationTest {
    private static final Path DATA = Path.of("..", "docs", "testdata", "S3_case2");
    private static final List<String> FILES = List.of(
            "school.csv", "student.csv", "plan.csv", "qualification.csv", "choice.csv", "rule_param.csv");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @Test
    void swappingOnlyTheTargetChoicesChangesTheFourBatchOutcome() throws Exception {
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
        assertThat(original.haAdmissions()).containsExactly("S04", "S05");
        assertThat(adjusted.haAdmissions()).containsExactly("S03", "S04");
        assertThat(original.students()).doesNotContain("S03").contains("S05");
        assertThat(adjusted.students()).doesNotContain("S05").contains("S03");
        assertThat(original.students()).hasSize(8).doesNotHaveDuplicates();
        assertThat(adjusted.students()).hasSize(8).doesNotHaveDuplicates();

        mvc.perform(get("/api/v1/runs/{run}/students/S03/admission-logs", original.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5))
                .andExpect(jsonPath("$[2].batch").value(3))
                .andExpect(jsonPath("$[2].choiceSeq").value(1))
                .andExpect(jsonPath("$[2].schoolCode").value("B"))
                .andExpect(jsonPath("$[2].reasonCode").value("QUOTA_FULL"))
                .andExpect(jsonPath("$[3].choiceSeq").value(2))
                .andExpect(jsonPath("$[3].schoolCode").value("A"))
                .andExpect(jsonPath("$[3].reasonCode").value("QUOTA_FULL"));
        mvc.perform(get("/api/v1/runs/{run}/students/S03/admission-logs", adjusted.id()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].reasonCode").value("NO_VOLUNTEER"))
                .andExpect(jsonPath("$[1].reasonCode").value("NO_VOLUNTEER"));
        mvc.perform(get("/api/v1/runs/{run}/admissions", adjusted.id()).param("batch", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].studentCode").value("S03"))
                .andExpect(jsonPath("$[0].seq").value(1));
        mvc.perform(get("/api/v1/runs/{run}/admissions", adjusted.id()).param("batch", "4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].studentCode").value("S11"))
                .andExpect(jsonPath("$[1].studentCode").value("S12"));
    }

    private CaseRun execute(boolean adjusted) throws Exception {
        var upload = multipart("/api/v1/imports");
        upload.param("importRequestId", adjusted ? "s3-adjusted-test" : "s3-original-test");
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
        List<String> students = StreamSupport.stream(admissions.spliterator(), false)
                .map(row -> row.path("studentCode").asText()).toList();
        List<String> ha = StreamSupport.stream(admissions.spliterator(), false)
                .filter(row -> row.path("batch").asInt() == 3 && "A".equals(row.path("schoolCode").asText()))
                .map(row -> row.path("studentCode").asText()).toList();
        return new CaseRun(run, version, students, ha);
    }

    private record CaseRun(String id, String version, List<String> students, List<String> haAdmissions) {
    }
}
