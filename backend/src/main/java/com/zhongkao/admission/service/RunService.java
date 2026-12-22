package com.zhongkao.admission.service;

import com.zhongkao.admission.domain.Batch;
import com.zhongkao.admission.domain.Candidate;
import com.zhongkao.admission.domain.Dataset;
import com.zhongkao.admission.domain.Plan;
import com.zhongkao.admission.domain.RunParams;
import com.zhongkao.admission.domain.RunStatus;
import com.zhongkao.admission.domain.SimulationRun;
import com.zhongkao.admission.domain.Student;
import com.zhongkao.admission.domain.Volunteer;
import com.zhongkao.admission.engine.BatchContext;
import com.zhongkao.admission.engine.CandidateFactory;
import com.zhongkao.admission.engine.DatasetPlanResolver;
import com.zhongkao.admission.engine.FirstBatchRunner;
import com.zhongkao.admission.engine.RankedBatchRunner;
import com.zhongkao.admission.engine.ReconcileResult;
import com.zhongkao.admission.engine.ReconcileService;
import com.zhongkao.admission.engine.RunState;
import com.zhongkao.admission.engine.TransferService;
import com.zhongkao.admission.repository.DatasetRepository;
import com.zhongkao.admission.repository.RunRepository;
import com.zhongkao.admission.support.Exceptions;
import com.zhongkao.admission.validation.DatasetValidator;
import com.zhongkao.admission.validation.ValidationResult;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class RunService {
    private final DatasetRepository datasetRepository;
    private final RunRepository runRepository;
    private final DatasetValidator validator;
    private final ReconcileService reconcileService = new ReconcileService();
    private final TransferService transferService = new TransferService();

    public RunService(DatasetRepository datasetRepository, RunRepository runRepository,
                      DatasetValidator validator) {
        this.datasetRepository = datasetRepository;
        this.runRepository = runRepository;
        this.validator = validator;
    }

    @Transactional
    public RunView createRun(CreateRunRequest request) {
        if (request == null || request.dataVersion() == null || request.dataVersion().isBlank()) {
            throw Exceptions.invalid("dataVersion 必填", null);
        }
        if (!datasetRepository.exists(request.dataVersion())) {
            throw Exceptions.notFound("数据版本不存在: " + request.dataVersion());
        }
        Dataset dataset = datasetRepository.load(request.dataVersion());
        RunParams params = RunParams.of(request.g1(), request.delta(), request.l(), request.maxScore());
        int year = request.year() == null ? inferYear(dataset) : request.year();
        int totalBatches = request.totalBatches() == null ? 2 : request.totalBatches();
        if (totalBatches != 2 && totalBatches != 4) {
            throw Exceptions.invalid("totalBatches 只能是 2 或 4", null);
        }
        ValidationResult validation = validator.validate(dataset, params, year);
        if (!validation.valid()) {
            throw Exceptions.invalid("运行前校验失败", validation.errors());
        }
        if (!Boolean.TRUE.equals(request.forceNew())) {
            var existing = runRepository.findReusable(dataset.dataVersion(), year, params, totalBatches);
            if (existing.isPresent()) {
                return toView(existing.get());
            }
        }
        long runId = runRepository.insertRun(dataset.dataVersion(), year, params, totalBatches);
        runRepository.initRunState(runId, dataset);
        SimulationRun run = runRepository.findById(runId)
                .orElseThrow(() -> new IllegalStateException("运行创建后无法读取"));
        return toView(run);
    }

    @Transactional
    public RunView execute(String runCode, ExecuteRequest request) {
        SimulationRun run = runRepository.lockById(parseRunId(runCode))
                .orElseThrow(() -> Exceptions.notFound("运行不存在: " + runCode));
        if (run.status() == RunStatus.COMPLETED) {
            throw Exceptions.conflict("RUN_COMPLETED", "运行已完成，重跑请新建运行");
        }
        if (run.status() == RunStatus.RECONCILE_FAILED) {
            throw Exceptions.conflict("RUN_COMPLETED", "运行对账失败，请新建运行");
        }
        Dataset dataset = datasetRepository.load(run.dataVersion());
        if (dataset == null) {
            throw Exceptions.notFound("运行引用的数据版本不存在");
        }
        int totalBatches = runRepository.totalBatches(run);
        List<Integer> batches = parseBatches(request == null ? null : request.batch(), totalBatches);
        RunState state = runRepository.loadState(run.id(), dataset);
        DatasetPlanResolver resolver = new DatasetPlanResolver(dataset);
        List<RunRepository.BatchProgress> progress = new ArrayList<>(runRepository.loadProgress(run.id()));
        int lastBatch = progress.stream()
                .filter(row -> "COMPLETED".equals(row.status()))
                .mapToInt(RunRepository.BatchProgress::batch)
                .max().orElse(0);

        for (int batch : batches) {
            RunRepository.BatchProgress current = progress.stream()
                    .filter(row -> row.batch() == batch)
                    .findFirst()
                    .orElseThrow(() -> new IllegalStateException("缺少批次进度: " + batch));
            if ("COMPLETED".equals(current.status())) {
                if (batches.size() == 1) {
                    throw Exceptions.conflict("RUN_COMPLETED", "第 " + batch + " 批已完成");
                }
                continue;
            }
            if (batch > 1) {
                RunRepository.BatchProgress previous = progress.stream()
                        .filter(row -> row.batch() == batch - 1).findFirst()
                        .orElseThrow();
                if (!"COMPLETED".equals(previous.status()) || !previous.transferDone()) {
                    throw Exceptions.conflict("BATCH_NOT_READY",
                            "第 " + (batch - 1) + " 批尚未完成，不能执行第 " + batch + " 批");
                }
            }

            runRepository.updateProgress(run.id(), batch, "RUNNING", false);
            runRepository.updateRun(run.id(), RunStatus.COMPUTING, lastBatch, null, null, false);
            List<Candidate> candidates = CandidateFactory.build(dataset, state, batch, run.year());
            BatchContext context = new BatchContext(batch, candidates, resolver, state, run.params(), run.year());
            if (batch == Batch.FIRST.code()) {
                new FirstBatchRunner().run(context);
            } else {
                new RankedBatchRunner().run(context);
            }

            if (batch <= Batch.SECOND.code()) {
                transferService.transfer(dataset, state, run.id(), batch);
            }
            runRepository.persistBatch(run.id(), batch, dataset, state);
            state.clearPersistedSkipLogs();
            runRepository.updateProgress(run.id(), batch, "COMPLETED", true);
            current = new RunRepository.BatchProgress(batch, "COMPLETED", true);
            for (int i = 0; i < progress.size(); i++) {
                if (progress.get(i).batch() == batch) {
                    progress.set(i, current);
                }
            }
            lastBatch = batch;
        }

        boolean finalBatch = lastBatch == totalBatches;
        if (finalBatch) {
            ReconcileResult reconcile = reconcileService.reconcile(dataset, state);
            if (reconcile.clean()) {
                runRepository.updateRun(run.id(), RunStatus.COMPLETED, lastBatch, 0, null, true);
            } else {
                runRepository.updateRun(run.id(), RunStatus.RECONCILE_FAILED, lastBatch,
                        reconcile.issueCount(), "对账失败，差异 " + reconcile.issueCount() + " 条", false);
            }
        } else {
            runRepository.updateRun(run.id(), RunStatus.RUNNING, lastBatch, null, null, false);
        }
        SimulationRun updated = runRepository.findById(run.id())
                .orElseThrow(() -> new IllegalStateException("运行更新后无法读取"));
        return toView(updated);
    }

    public RunView getRun(String runCode) {
        return toView(loadRun(runCode));
    }

    public List<AdmissionView> admissions(String runCode, Integer batch) {
        SimulationRun run = loadRun(runCode);
        return runRepository.admissions(run.id(), batch);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public RunStatisticsView statistics(String runCode) {
        SimulationRun run = loadRun(runCode);
        return runRepository.statistics(run.id(), run.dataVersion());
    }

    public List<BalanceView> balances(String runCode) {
        SimulationRun run = loadRun(runCode);
        return runRepository.balances(run.id());
    }

    public List<AdmissionLogView> admissionLogs(String runCode, String studentCode) {
        return runRepository.admissionLogs(loadRun(runCode).id(), studentCode);
    }


    /** 录取明细流式 CSV：先写 UTF-8 BOM 与表头，再由 JDBC 逐行写出。 */
    public void exportAdmissions(String runCode, Writer writer) throws IOException {
        SimulationRun run = loadRun(runCode);
        writer.write('\uFEFF');
        writer.write("录取顺序,考生编号,姓名,总分,同分序号,批次,志愿序号,学校编号,学校名称,计划编号\r\n");
        runRepository.exportAdmissions(run.id(), writer);
        writer.flush();
    }
    public List<StudentStatusView> students(String runCode) {
        SimulationRun run = loadRun(runCode);
        Dataset dataset = datasetRepository.load(run.dataVersion());
        Map<Long, AdmissionView> byStudent = new HashMap<>();
        for (AdmissionView view : admissions(runCode, null)) {
            byStudent.put(view.studentId(), view);
        }
        List<StudentStatusView> result = new ArrayList<>();
        for (Student student : dataset.students()) {
            AdmissionView view = byStudent.get(student.id());
            result.add(new StudentStatusView(
                    student.code(), student.name(), dataset.juniorSchool(student.juniorId()).code(),
                    student.totalScore(), student.tieNo(), view != null,
                    view == null ? null : view.batch(),
                    view == null ? null : view.schoolCode(),
                    view == null ? null : view.schoolName(),
                    view == null ? null : view.planCode(),
                    view == null ? null : view.seq()));
        }
        return result;
    }

    /** 结果查询分页；筛选、分页和计数均在数据库完成。 */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public StudentPageView studentsPage(String runCode, Integer page, Integer size,
                                        String keyword, String batch) {
        SimulationRun run = loadRun(runCode);
        int safePage = page == null || page < 1 ? 1 : page;
        int safeSize = size == null ? 50 : Math.min(Math.max(size, 1), 200);
        String normalizedBatch = batch == null || batch.isBlank() ? "all" : batch.trim();
        if (!"all".equals(normalizedBatch) && !"unadmitted".equals(normalizedBatch)
                && !normalizedBatch.matches("[1-4]")) {
            throw Exceptions.invalid("batch 仅支持 all、1~4 或 unadmitted",
                    Map.of("batch", normalizedBatch));
        }
        return runRepository.studentsPage(run.id(), run.dataVersion(), safePage, safeSize,
                keyword == null ? "" : keyword, normalizedBatch);
    }

    public List<TransferView> transfers(String runCode) {
        SimulationRun run = loadRun(runCode);
        return runRepository.transfers(run.id());
    }

    public ReconcileResponse reconcile(String runCode) {
        SimulationRun run = loadRun(runCode);
        Dataset dataset = datasetRepository.load(run.dataVersion());
        RunState state = runRepository.loadState(run.id(), dataset);
        ReconcileResult result = reconcileService.reconcile(dataset, state);
        return new ReconcileResponse(result.clean(), result.issueCount(), result.issues());
    }

    private SimulationRun loadRun(String runCode) {
        return runRepository.findById(parseRunId(runCode))
                .orElseThrow(() -> Exceptions.notFound("运行不存在: " + runCode));
    }

    private long parseRunId(String runCode) {
        try {
            return Long.parseLong(runCode);
        } catch (NumberFormatException exception) {
            throw Exceptions.notFound("运行不存在: " + runCode);
        }
    }

    private List<Integer> parseBatches(String spec, int totalBatches) {
        if (spec == null || spec.isBlank() || "all".equalsIgnoreCase(spec)) {
            List<Integer> batches = new ArrayList<>();
            for (int batch = 1; batch <= totalBatches; batch++) {
                batches.add(batch);
            }
            return batches;
        }
        try {
            int batch = Integer.parseInt(spec.trim());
            if (batch < 1 || batch > 4) {
                throw Exceptions.invalid("batch 只能是 1～4 或 all", null);
            }
            if (batch > totalBatches) {
                throw Exceptions.conflict("BATCH_NOT_IMPLEMENTED", "本次运行范围不含第 " + batch + " 批");
            }
            return List.of(batch);
        } catch (NumberFormatException exception) {
            throw Exceptions.invalid("batch 只能是 1～4 或 all", null);
        }
    }

    private int inferYear(Dataset dataset) {
        return dataset.plans().stream().mapToInt(Plan::year).max()
                .orElseGet(() -> dataset.volunteers().stream().mapToInt(Volunteer::year).max().orElse(2026));
    }

    private RunView toView(SimulationRun run) {
        int totalBatches = runRepository.totalBatches(run);
        List<RunRepository.BatchProgress> progress = runRepository.loadProgress(run.id());
        int currentBatch = progress.stream()
                .filter(row -> "COMPLETED".equals(row.status()))
                .mapToInt(RunRepository.BatchProgress::batch)
                .max().orElse(0);
        return new RunView(run.code(), run.dataVersion(), run.year(), run.params().g1(),
                run.params().delta(), run.params().l(), run.params().maxScore(),
                totalBatches, run.status().name(), currentBatch,
                run.failureReason(), run.createdAt(), run.completedAt());
    }
}
