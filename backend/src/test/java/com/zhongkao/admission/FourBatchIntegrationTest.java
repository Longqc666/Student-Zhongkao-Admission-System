package com.zhongkao.admission;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhongkao.admission.service.RunService;
import com.zhongkao.admission.support.ApiException;
import com.zhongkao.admission.web.dto.AdmissionView;
import com.zhongkao.admission.web.dto.BalanceView;
import com.zhongkao.admission.web.dto.CreateRunRequest;
import com.zhongkao.admission.web.dto.ExecuteRequest;
import com.zhongkao.admission.web.dto.RunView;
import com.zhongkao.admission.web.dto.StudentStatusView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class FourBatchIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired RunService runs;
    @Autowired JdbcTemplate jdbc;

    @Test
    void s2RecordsAdmissionOrderAndIsolatedBalancesAcrossFourBatches() throws Exception {
        String version = importS2("four-batch-s2");
        RunView run = runs.createRun(request(version, 4, true));
        String code = run.runCode();

        assertThatThrownBy(() -> runs.execute(code, new ExecuteRequest("3")))
                .isInstanceOf(ApiException.class).hasMessageContaining("第 2 批尚未完成");
        runs.execute(code, new ExecuteRequest("1"));
        long runId = Long.parseLong(code);
        String firstBatchResults = "SELECT id FROM admission_result WHERE run_id = ? AND batch = 1 ORDER BY id";
        String firstBatchLogs = "SELECT id FROM admission_log WHERE run_id = ? AND batch = 1 ORDER BY id";
        List<Long> firstResultIds = jdbc.queryForList(firstBatchResults, Long.class, runId);
        List<Long> firstLogIds = jdbc.queryForList(firstBatchLogs, Long.class, runId);
        assertThat(firstResultIds).isNotEmpty();
        assertThat(firstLogIds).isNotEmpty();
        runs.execute(code, new ExecuteRequest("2"));
        assertThatThrownBy(() -> runs.execute(code, new ExecuteRequest("4")))
                .isInstanceOf(ApiException.class).hasMessageContaining("第 3 批尚未完成");

        assertThat(runs.execute(code, new ExecuteRequest("3")).currentBatch()).isEqualTo(3);
        assertThat(runs.balances(code).stream().filter(row -> row.batch() == 4))
                .allSatisfy(row -> assertThat(row.remain()).isEqualTo(row.initialQuota()));
        assertThat(runs.execute(code, new ExecuteRequest("all")).status()).isEqualTo("COMPLETED");
        assertThat(runs.getRun(code).currentBatch()).isEqualTo(4);
        assertThat(runs.reconcile(code).issueCount()).isZero();
        assertThat(jdbc.queryForList(firstBatchResults, Long.class, runId)).isEqualTo(firstResultIds);
        assertThat(jdbc.queryForList(firstBatchLogs, Long.class, runId)).isEqualTo(firstLogIds);

        List<AdmissionView> all = runs.admissions(code, null);
        assertThat(all).hasSize(15).extracting(AdmissionView::studentCode)
                .doesNotHaveDuplicates().doesNotContain("C16", "C17");
        List<AdmissionView> h01 = runs.admissions(code, 3).stream()
                .filter(row -> row.schoolCode().equals("H-01")).toList();
        assertThat(h01).extracting(AdmissionView::studentCode).containsExactly("C08", "C13", "C14", "C11");
        assertThat(h01).extracting(AdmissionView::score).containsExactly(690, 660, 645, 675);
        assertThat(runs.admissions(code, 4)).extracting(AdmissionView::studentCode)
                .containsExactly("C09", "C12", "C15");
        assertThat(runs.balances(code).stream().filter(row -> row.batch() >= 3))
                .extracting(BalanceView::remain).containsExactly(0, 0, 0, 2);
        assertThat(runs.transfers(code)).isEmpty();
        assertThat(reasonCodes(code, "C16")).containsExactly(
                "NO_VOLUNTEER", "BELOW_LINE", "QUOTA_FULL", "QUOTA_FULL", "QUOTA_FULL");
        assertThat(reasonCodes(code, "C17")).containsExactly(
                "NO_VOLUNTEER", "BELOW_LINE", "BELOW_LINE", "BELOW_LINE");
        assertThat(reasonCodes(code, "C01")).contains("ALREADY_ADMITTED");

        var plans = runs.statistics(code);
        assertThat(plans.totalStudents()).isEqualTo(17);
        assertThat(plans.scores().stream().mapToLong(row -> row.count()).sum()).isEqualTo(15);
        assertThat(plans.plans()).filteredOn(row -> row.batch() == 3 && row.schoolCode().equals("H-01"))
                .singleElement().satisfies(row -> {
                    assertThat(row.minScore()).isEqualTo(645);
                    assertThat(row.lastStudent().studentCode()).isEqualTo("C11");
                    assertThat(row.lastStudent().score()).isEqualTo(675);
                    assertThat(row.lastStudent().seq()).isEqualTo(2);
                });
        assertThat(plans.plans()).filteredOn(row -> row.schoolCode().equals("H-04"))
                .singleElement().satisfies(row -> {
                    assertThat(row.minScore()).isNull();
                    assertThat(row.lastStudent()).isNull();
                });
        mvc.perform(get("/api/v1/runs/{code}/statistics", code))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalStudents").value(17));
        assertThat(runs.studentsPage(code, 2, 4, "", "all").content())
                .extracting(StudentStatusView::studentCode).containsExactly("C05", "C06", "C07", "C08");
        assertThat(runs.studentsPage(code, 1, 50, "", "unadmitted").filteredTotal()).isEqualTo(2);
        assertThat(runs.studentsPage(code, 1, 50, "", "4").filteredTotal()).isEqualTo(3);

        List<StudentStatusView> students = runs.students(code);
        assertThat(students).hasSize(17);
        assertThat(students).filteredOn(row -> !row.admitted())
                .extracting(StudentStatusView::studentCode)
                .containsExactlyInAnyOrder("C16", "C17");
        assertThat(students).filteredOn(StudentStatusView::admitted).hasSize(15);
    }

    @Test
    void twoBatchAndFourBatchResultsAreReusedOnlyWithinTheirOwnScope() throws Exception {
        String version = importS2("four-batch-reuse");
        RunView two = runs.createRun(reuseRequest(version, 2, true));
        runs.execute(two.runCode(), new ExecuteRequest("all"));
        RunView four = runs.createRun(reuseRequest(version, 4, false));
        assertThat(four.runCode()).isNotEqualTo(two.runCode());
        assertThat(four.totalBatches()).isEqualTo(4);
        runs.execute(four.runCode(), new ExecuteRequest("all"));
        assertThat(runs.createRun(reuseRequest(version, 2, false)).runCode()).isEqualTo(two.runCode());
        assertThat(runs.createRun(reuseRequest(version, 4, false)).runCode()).isEqualTo(four.runCode());
    }

    private String importS2(String id) throws Exception {
        var request = multipart("/api/v1/imports");
        request.param("importRequestId", id);
        for (String file : List.of("school.csv", "student.csv", "plan.csv", "qualification.csv",
                "choice.csv", "rule_param.csv")) {
            byte[] input = Files.readAllBytes(Path.of("..", "docs", "testdata", "S2", file));
            request.file(new MockMultipartFile("files", file, "text/csv", input));
        }
        var result = mvc.perform(request).andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true)).andReturn();
        return json.readTree(result.getResponse().getContentAsString()).path("datasetId").asText();
    }

    private CreateRunRequest request(String version, int batches, boolean forceNew) {
        return new CreateRunRequest(version, 2026, 720, 40, 600, 810, batches, forceNew);
    }

    private CreateRunRequest reuseRequest(String version, int batches, boolean forceNew) {
        return new CreateRunRequest(version, 2026, 720, 40, 600, 809, batches, forceNew);
    }

    private List<String> reasonCodes(String runCode, String student) {
        return jdbc.queryForList("""
                SELECT l.reason_code FROM admission_log l JOIN student s ON s.id = l.student_id
                WHERE l.run_id = ? AND s.student_no = ? ORDER BY l.batch, l.choice_seq
                """, String.class, Long.parseLong(runCode), student);
    }
}
