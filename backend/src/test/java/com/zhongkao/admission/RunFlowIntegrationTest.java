package com.zhongkao.admission;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.zhongkao.admission.service.ImportService;
import com.zhongkao.admission.service.RunService;
import com.zhongkao.admission.web.dto.AdmissionView;
import com.zhongkao.admission.web.dto.BalanceView;
import com.zhongkao.admission.web.dto.CreateRunRequest;
import com.zhongkao.admission.web.dto.ExecuteRequest;
import com.zhongkao.admission.web.dto.ImportRequest;
import com.zhongkao.admission.web.dto.ImportResult;
import com.zhongkao.admission.web.dto.ReconcileResponse;
import com.zhongkao.admission.web.dto.RunView;
import com.zhongkao.admission.web.dto.TransferView;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.InputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 端到端冒烟：导入 → 建运行 → 执行第一、二批 → 结转 → 对账。
 * 使用 H2 内存库与 Flyway V1 脚本；期望值与 S1 AI 草稿对齐，仍待人工复核。
 */
@SpringBootTest
class RunFlowIntegrationTest {
    @Autowired
    ImportService importService;
    @Autowired
    RunService runService;
    @Autowired
    ObjectMapper objectMapper;

    @Test
    void S1_导入到对账全流程() throws Exception {
        ImportRequest request;
        try (InputStream input = getClass().getResourceAsStream("/s1.json")) {
            assertThat(input).isNotNull();
            request = objectMapper.readValue(input, ImportRequest.class);
        }
        ImportResult imported = importService.importData(request);
        assertThat(imported.dataVersion()).isNotBlank();
        assertThat(imported.studentCount()).isEqualTo(5);

        RunView run = runService.createRun(new CreateRunRequest(
                imported.dataVersion(), 2026, 720, 40, 600, 810, 2, true));
        assertThat(run.status()).isEqualTo("RUNNING");

        RunView executed = runService.execute(run.runCode(), new ExecuteRequest("all"));
        assertThat(executed.status()).isEqualTo("COMPLETED");
        assertThat(executed.currentBatch()).isEqualTo(2);
        assertThat(runService.reconcile(run.runCode()).issueCount()).isZero();

        List<AdmissionView> admissions = runService.admissions(run.runCode(), null);
        assertThat(admissions).hasSize(4);
        assertThat(admissions).extracting(AdmissionView::studentCode)
                .containsExactlyInAnyOrder("C01", "C03", "C04", "C05");
        assertThat(admissions).extracting(AdmissionView::studentCode).doesNotContain("C02");

        List<BalanceView> balances = runService.balances(run.runCode());
        assertThat(balances).anySatisfy(balance -> {
            assertThat(balance.planCode()).isEqualTo("P-A-3");
            assertThat(balance.transferIn()).isEqualTo(1);
            assertThat(balance.remain()).isEqualTo(5);
        });
        assertThat(balances).anySatisfy(balance -> {
            assertThat(balance.planCode()).isEqualTo("P-B-3");
            assertThat(balance.transferIn()).isEqualTo(1);
            assertThat(balance.remain()).isEqualTo(3);
        });

        List<TransferView> transfers = runService.transfers(run.runCode());
        assertThat(transfers).hasSize(2);
        assertThat(transfers).extracting(TransferView::sourcePlanCode)
                .containsExactlyInAnyOrder("P-A-乙", "P-B-乙");

        ReconcileResponse reconcile = runService.reconcile(run.runCode());
        assertThat(reconcile.clean()).isTrue();
        assertThat(reconcile.issueCount()).isZero();
    }

    @Test
    void 支持分批执行且第二批必须等第一批结转完成() throws Exception {
        ImportRequest request;
        try (InputStream input = getClass().getResourceAsStream("/s1.json")) {
            request = objectMapper.readValue(input, ImportRequest.class);
        }
        ImportResult imported = importService.importData(request);
        RunView run = runService.createRun(new CreateRunRequest(
                imported.dataVersion(), 2026, 720, 40, 600, 810, 2, true));

        RunView afterFirst = runService.execute(run.runCode(), new ExecuteRequest("1"));
        assertThat(afterFirst.status()).isEqualTo("RUNNING");
        assertThat(afterFirst.currentBatch()).isEqualTo(1);

        RunView afterSecond = runService.execute(run.runCode(), new ExecuteRequest("2"));
        assertThat(afterSecond.status()).isEqualTo("COMPLETED");
        assertThat(afterSecond.currentBatch()).isEqualTo(2);
        assertThat(runService.reconcile(run.runCode()).clean()).isTrue();
    }
}
