# AI 使用记录

| 项目 | 内容 |
| --- | --- |
| 文档编号 | AI-01 |
| 版本 | v1.30 |
| 日期 | 2026-12-20 |
| 维护人 | 庞华杰（组长） |
| 状态 | 持续记录 |

## 1. 记录要求

任务书六允许合理使用 AI 辅助，但要求说明使用环节，并由组员对代码、规则和测试结果负责，**不得伪造测试或协作记录**。据此约定：

- 每次使用 AI 辅助生成或修改仓库内容，须在下表登记：日期、环节、工具/方式、产出、核实状态、核实人。
- AI 产出在核实前一律视为**草稿**：文档需组员复核，代码需人工评审并通过测试，规则需与任务书逐条对照。
- 以下内容**不得**由 AI 生成或代为确认：人工推演预期、测试通过结论、评审签字、成员贡献比例、教师通知与日期。
- 对应 PR 或提交说明中注明“AI 辅助”，并链接本记录条目；第 3 周建立 PR 模板后增加勾选项。

## 2. 使用记录

| 条目 | 日期 | 环节 | 方式 | 产出 | 核实状态 | 核实人 |
| --- | --- | --- | --- | --- | --- | --- |
| AI-01 | 2026-11-17 | 需求与规则梳理 | AI 辅助起草、按任务书逐条对照交叉检查 | `docs/需求与规则清单.md` v0.1 | 待组员核实（M1 评审） | 练悦 |
| AI-02 | 2026-11-17 | 阶段计划与分工 | AI 辅助起草里程碑、门禁与风险表 | `docs/阶段计划.md` v1.0 | 待组员核实（M1 评审） | 全员 |
| AI-03 | 2026-11-17 | 技术选型与环境说明 | AI 辅助整理版本基线、选型对比与命令 | `docs/技术选型与环境说明.md` v1.0 | 待组员核实（M1 评审） | 彭靖毅 |
| AI-04 | 2026-11-18 | 文档校对 | AI 辅助统一成员姓名、检查术语一致性 | README、阶段计划修订提交 | 已提交，组内可追溯 | 庞华杰 |
| AI-05 | 2026-11-19 | M1 会前自检与规则裁定 | AI 辅助按任务书核对基线、实测开发环境、起草决策记录 | `docs/决策记录.md`、`docs/meetings/2026-11-19-M1需求基线评审会前自检.md`、ENV-01 v1.1 | 组长复核；规则裁定待 2026-11-20 评审追认 | 庞华杰、全员 |
| AI-06 | 2026-11-19 | 任务追踪建立 | AI 辅助按阶段计划批量建立 GitHub 里程碑与 issue | GitHub Milestones × 6、任务 issue × 42 | 组长复核标题、负责人与完成标准 | 庞华杰 |
| AI-07 | 2026-12-01 | 第二批投档技术方案（3.3 前置） | AI 辅助起草设计与边界清单，规则条目逐条对照 REQ-01 / DEC 记录 | `docs/第二批投档设计.md` v0.1 | 待廖浩廷复核、组长评审；未实现未测试 | 廖浩廷、庞华杰 |
| AI-08 | 2026-12-01 | 必测场景 T-02 / T-07 数据构造 | AI 辅助构造小数据集并起草逐轮推演 | `docs/testdata/S1_第二批隔离_输入.md`、`S1_第二批隔离_预期结果.md` | **人工预期未完成**：须本人手工重推 + 第二人独立复核签字后方可封版 | 廖浩廷、何奕佳 |
| AI-09 | 2026-12-01 | 数据建模与持久化（2.1 / 2.2 / 3.5 的库内部分） | AI 辅助起草表结构、ER 图与对账脚本；本人在本机 MySQL 8.0.44 实际执行并核对结果 | `docs/数据库设计.md` v1.4、`docs/images/er-diagram.png`、`backend/src/main/resources/db/migration/V1__init_schema.sql`、`db/check/reconcile.sql`、`db/check/selftest.sql` | 已实测（MySQL 8.0.44）：空库建表 14 张 / 外键 26 个 / 非主键索引 45 个、重复执行无副作用、对账 10 项自测命中违规（C2/C6/C7/C10/C11）；待 M2 评审与交叉复核 | 彭靖毅（待练悦、庞华杰复核） |
| AI-10 | 2026-12-01 | 技术选型与环境说明（1.3 补充） | AI 辅助整理成员机差异与免安装 MySQL 实测步骤，命令与输出均为本机实际执行 | `docs/技术选型与环境说明.md` v1.2（§3.3、§7.2、§12、§14） | 已实测 MySQL 8.0.44 建库建服务、手动启停与 10061 报错复现；补登说明：该产出完成于当日上午，登记时与 AI-09 一并补记；PR #50 描述中写的「AI 辅助说明见 AI-08」即指本条（编号按合并顺序顺延为 AI-10） | 彭靖毅 |
| AI-11 | 2026-12-02 | 场景清单与小数据集输入（任务 1.6、2.5） | AI 辅助按任务书 12 项必测场景设计 S1～S3 覆盖矩阵，构造 S2 四批贯通输入 | `docs/testdata/场景清单.md`、`docs/testdata/S2_四批贯通_输入.md` | 待何奕佳逐条核对规则映射与数据一致性、M2 评审 | 何奕佳 |
| AI-12 | 2026-12-02 | S2 逐轮推演（任务 2.6） | AI 辅助整理逐轮台账与断言清单，并用独立脚本交叉核对算术（脚本不入库、不作为预期来源） | `docs/testdata/S2_四批贯通_预期结果.md` | **人工预期未完成**：须何奕佳手工重推 + 第二人（建议廖浩廷）独立复核后升 v1.0 | 何奕佳、廖浩廷 |
| AI-13 | 2026-11-20、2026-12-01 | Issue #2 需求清单同步 | AI 辅助对照 DEC-01～DEC-08 和 PR #52，按 PR #44 评审及 Issue #22 确认同步志愿目标、导入校验和数据版本口径，检查需求编号和冗余章节 | `docs/需求与规则清单.md` v1.0 | 已对照组长评审回复和数据库设计检查文档，M1 追认待补记录 | 练悦 |
| AI-14 | 2026-12-01 | 第二批投档技术方案（3.3 前置） | AI 辅助起草设计与边界清单，规则条目逐条对照 REQ-01 / DEC 记录 | `docs/第二批投档设计.md` v0.1 | 待廖浩廷复核、组长评审；未实现未测试 | 廖浩廷、庞华杰 |
| AI-15 | 2026-12-01 | 必测场景 T-02 / T-07 数据构造 | AI 辅助构造小数据集并起草逐轮推演 | `docs/testdata/S1_第二批隔离_输入.md`、`S1_第二批隔离_预期结果.md` | **人工预期未完成**：须本人手工重推 + 第二人独立复核签字后方可封版 | 廖浩廷、何奕佳 |
| AI-16 | 2026-12-07、2026-12-08 | 余额同步与索引设计（3.5 / 4.5 文档部分） | AI 辅助起草设计文档；索引清单与表数取自本机 MySQL 8.0.44 `information_schema` 实测；2026-12-08 在临时实例造数（3 万考生 / 12 万志愿）后补跑 EXPLAIN 实测 | `docs/余额同步设计.md` v0.1、`docs/索引说明.md` v0.2 | 已实测：§8 四条主路径全部命中预期索引（student 覆盖索引无 filesort、result 倒序扫描、log 走 idx_log_student）；SQL 模板尚未在代码中实现 | 彭靖毅（待复核） |
| AI-17 | 2026-12-01 | 核心投档算法设计 | AI 辅助整理规则、流程图、伪代码及边界测试 | `docs/核心算法说明.md` v0.2 | 待人工复核，尚未实现及测试 | 庞延新 |
| AI-18 | 2026-12-07 | 模块与接口边界（2.4） | AI 辅助起草分层、模块职责、公共组件签名、REST 合同与事务边界，并逐条对照 DB-01 / 核心算法说明 / DES-02 | `docs/接口清单.md` v0.1 | 待彭靖毅、何奕佳复核；未实现、未测试 | 彭靖毅、何奕佳 |
| AI-19 | 2026-12-08 | 3.7 断言测试用例清单 | AI 辅助把 S1/S2 人工预期与任务书 12 项必测场景翻译成用例骨架（未执行、不含测试结果） | `docs/testdata/3.7_断言测试用例.md` | 待何奕佳核对并在代码落地后执行 | 何奕佳 |
| AI-20 | 2026-12-08 | 第 3 周后端按 #49 表结构迁移 | AI 辅助把已有导入/投档/结转/对账实现从旧表名迁到 #49 的 `school`/`choice`/`admission_run` 等 14 张表，补 `V2__plan_no.sql` 与 H2 等价迁移 | `backend/`、`docs/第3周实现交接.md` | 已实测：`mvnw verify` 19 个测试通过、前端构建通过；**MySQL 生产迁移未在本机复测**，待彭靖毅复核 | 彭靖毅、庞华杰 |
| AI-21 | 2026-12-08 | 第 3 周公共投档组件（#17） | AI 辅助生成 `domain.dto` / `domain.sort` 公共组件（RunParams、CandidateView、PlanRef、GradientLine、CandidateComparator、GradientBuckets、BatchPolicy）与 21 项单测；工程骨架、前端 Vitest 冒烟与 CI 在合并时复用 main 已有实现 | `backend/src/main/java/com/zhongkao/admission/domain/dto/`、`.../domain/sort/`、`backend/src/test/java/com/zhongkao/admission/domain/sort/SortComponentsTest.java` | 已实测：合并后后端 `mvnw verify` 全部测试通过、前端 `npm run build` / `npm run test:unit` 通过；公共组件签名与 `docs/接口清单.md` v0.1 §5.1～§5.7 逐项核对 | 庞延新（自测）、庞华杰（待评审） |
| AI-22 | 2026-12-08 | CSV 导入接口与幂等（#22） | AI 辅助补齐 `multipart/form-data` 导入、六个 CSV 到内部模型的映射、`importRequestId` 幂等与 409 冲突，并补 `import_request` 表（V3）与集成测试 | `backend/src/main/java/com/zhongkao/admission/service/CsvImportService.java`、`web/CsvImportController.java`、`support/CsvReader.java`、`db/migration/V3__import_request.sql`、`CsvImportIntegrationTest` | 已实测：`mvnw verify` 44 个测试通过（含 CsvImportIntegrationTest 的导入、V-08 与错误定位用例）；本机启动后用 S1 六个 CSV 跑通只校验/正式导入/重复导入/换内容 409，写库与对账结果符合预期；#22 联调待练悦复核 | 练悦、庞华杰 |
| AI-23 | 2026-12-08 | CSV 导入接口与幂等（#22） | AI 辅助补齐 `multipart/form-data` 导入、六个 CSV 到内部模型的映射、`importRequestId` 幂等与 409 冲突，并补 `import_request` 表（V3）与集成测试 | `backend/src/main/java/com/zhongkao/admission/service/CsvImportService.java`、`web/CsvImportController.java`、`support/CsvReader.java`、`db/migration/V3__import_request.sql`、`CsvImportIntegrationTest` | 已实测：`mvnw verify` 42 个测试通过（含新增 CsvImportIntegrationTest）；本机启动后用 S1 六个 CSV 跑通只校验/正式导入/重复导入/换内容 409，写库与对账结果符合预期；#22 联调待练悦复核 | 练悦、庞华杰 |
| AI-24 | 2026-12-08 | 可复现虚构数据生成器（#27） | Codex 辅助实现六个 CSV、生成清单及规则检查，执行本机复现和 H2 联调 | `scripts/generate_synthetic_data.py`、`scripts/test_generate_synthetic_data.py`、`scripts/README.md` | 已有本机命令与接口实测记录，待组员复核参数和测试结论 | 练悦（待复核） |
| AI-25 | 2026-12-08 | 设计报告框架与 README 同步（#37） | Codex 辅助按任务书六整理目录与资料入口，并根据已合入代码和本机验证记录同步 README | `docs/设计报告.md`、`README.md` | 已检查本地链接，并核对导入复测与生成器记录，待组员评审 | 练悦（待复核） |
| AI-26 | 2026-12-08 | 前端数据管理与 CSV 导入（#32） | Codex 辅助实现文件选择、只校验、错误定位、正式导入和数据版本刷新，编写前端测试并执行浏览器联调 | `frontend/src/App.vue`、`frontend/src/CsvImportPanel.vue`、`frontend/src/csvImport.ts`、`frontend/src/csvImport.test.ts` | 本机构建和 5 项前端测试通过，已在 Edge 和独立 H2 库复现 S1 缺文件、V-08 拦截和成功写入，待组员评审 | 练悦（待复核） |

| AI-27 | 2026-12-08 | 前端骨架（路由、API 层、数据版本共享状态） | AI 辅助搭建 vue-router 路由与视图占位、抽 api/client 与共享类型、把数据版本表抽成组件并加导入时间列 | `frontend/src/router/*`、`frontend/src/api/client.ts`、`frontend/src/types/api.ts`、`frontend/src/stores/datasets.ts`、`frontend/src/components/DataVersionTable.vue`、`frontend/src/views/*` | 待何奕佳复核；本机 npm run build 与 7 项单测通过 | 何奕佳 |
| AI-28 | 2026-12-13 | S2 引擎断言测试（3.7） | AI 辅助构造 Fixtures.s2 与 S2EngineTest（前两批 8 条），并记录与推演文档的口径差异 | `backend/src/test/java/com/zhongkao/admission/engine/S2EngineTest.java`、`Fixtures.java`、`docs/testdata/3.7_断言测试用例.md` | 待何奕佳复核；本机 mvn test 52 项通过、1 项跳过 | 何奕佳 |
| AI-29 | 2026-12-13 | 前端查询与统计页（4.6 / 4.7 页面部分） | AI 辅助实现 runs API 封装、查询页筛选、统计页聚合（最低分与末位考生分开计算）与分数分布 | `frontend/src/api/runs.ts`、`frontend/src/stats.ts`、`frontend/src/views/QueryView.vue`、`frontend/src/views/StatsView.vue` | 待何奕佳复核；本机 npm run build 与 13 项单测通过 | 何奕佳 |
| AI-30 | 2026-12-14 | 统计页评审修复（#73 复测意见） | AI 辅助按练悦的联调意见修复：参数取自运行记录、补截断梯度档、Δ≤0 保护，并补 2 项单测 | `frontend/src/stats.ts`、`frontend/src/views/StatsView.vue`、`frontend/src/stats.test.ts` | 待何奕佳复核；本机 build 通过、15 项单测通过，CI 双绿 | 何奕佳 |
| AI-31 | 2026-12-14 | 投档执行页与结果导出（4.3 / 5.2 页面部分） | AI 辅助实现运行创建与批次执行、余额/结转/对账展示，以及计划统计 CSV 导出（含转义与 BOM） | `frontend/src/views/RunView.vue`、`frontend/src/export.ts`、`frontend/src/views/StatsView.vue` | 待何奕佳复核；本机 build 通过、21 项单测通过 | 何奕佳 |
| AI-32 | 2026-12-15 | 前端联调修复（#75 复测意见） | AI 辅助修复：导出文件名用已加载运行编号并在不一致时禁用导出；载入失败清空旧运行；G1=L 时补第一档 | `frontend/src/views/StatsView.vue`、`RunView.vue`、`stats.ts`、`stats.test.ts` | 待何奕佳复核；本机 23 项单测通过、build 通过 | 何奕佳 |
| AI-33 | 2026-12-15 | 前端接入第三、第四批投档执行 | AI 辅助在 RunView 增加运行范围（两批/四批）与第 1–4 批逐个执行按钮，默认两批以兼容后端尚未合并 #77 的现状 | `frontend/src/views/RunView.vue` | 待何奕佳复核；本机 build 通过、23 项单测通过 | 何奕佳 |

| AI-35 | 2026-12-15 | 第三、第四批统一投档、联调及滑档案例二（#24、#25、#31、#35） | Codex 辅助实现批次编排、投档日志、V4 迁移、S2 回归和案例 A/B 的 CSV、对照页面与记录 | `backend/`、`frontend/src/views/CaseView.vue`、`docs/testdata/S3_case2/`、`docs/第4周四批联调记录_庞延新.md` | 本地 H2 四批与 A/B 对照实测，前端通过构建及单测；练悦已在 MySQL 8.0.46 完成四批与 V3→V4 存量迁移复验（见 PR #77 评论）；案例二 A/B 人工推演台账已由本人 2026-12-15 补齐，待廖浩廷独立人工复核与阶段验收 | 庞延新、廖浩廷（待人工复核） |

| AI-36 | 2026-12-15 | 第二批边界与隔离回归测试（隔离反证、同分序号、控制线边界、T-09 空结果与不足额、前批已录排除、一人一条录取）、S3 案例二独立复核、PR #77 复核意见 | AI 辅助起草 JUnit 测试与文档表格；本地 JDK 21 实际执行测试 | `backend/src/test/java/com/zhongkao/admission/engine/SecondBatchRulesTest.java`、`docs/testdata/S3_case2/README.md`、`docs/第4周四批复核意见_廖浩廷.md` | `./mvnw test -Dtest="SecondBatchS1Test,SecondBatchRulesTest"` 9 条通过；案例二独立复核与庞延新台账、系统实测差异 0 处 | 廖浩廷 |
| AI-37 | 2026-12-15 | S2 四批贯通人工复核与庞延新三、四批记录核对（#15） | AI 辅助按 S2 原始输入独立复算四批台账、核对 TD-S2-02 的 35 行台账与 16 条断言，并起草复核记录；对照系统实测（FourBatchIntegrationTest） | `docs/testdata/S2_四批贯通_独立复核_廖浩廷.md`、`docs/testdata/S2_第三四批推演_复核表_庞延新.md` | 业务结果与 TD-S2-02 v0.1 一致（差异 0 处）；记录/口径差异 4 处（C17 日志、原因码命名、庞记录 B4/C2 附注），均为表述层不影响结果；待何奕佳本人重推、庞延新更正后升 v1.0 | 廖浩廷 |
| AI-38 | 2026-12-13 | 设计报告阶段完善（#40） | Codex 辅助核对任务书、代码、PR 及组员已有记录，撰写阶段报告，执行 S1 浏览器联调、前两批运行和本机回归 | `docs/设计报告.md`、`docs/images/data-import-v08.png`、`docs/images/data-import-s1.png` | 实测后端 44 项及前端 7 项通过，S1 对账 0 差异，报告待组员评审；全量性能及贡献占比待确认 | 练悦（待复核） |
| AI-39 | 2026-12-15 | 滑档案例一（#34） | AI 辅助构造 S3_case1 输入、对照页面入口、案例测试与原因说明，并用本机 H2 + Vite 实际运行截图 | `docs/testdata/S3_case1/`、`backend/src/test/java/com/zhongkao/admission/Case1IntegrationTest.java`、`frontend/src/views/CaseView.vue`、`frontend/src/api/caseComparison.ts`、`docs/images/case1-before-after.png`、`scripts/capture_case_screenshots.mjs` | 本机 `mvnw verify` 全量通过、前端构建/单测通过；A/B 只差 S03 两条第三批志愿，系统输出与 [案例一 README](./testdata/S3_case1/README.md) 一致；**人工预期与独立复核待庞华杰、何奕佳按 DEC-10 补签** | 庞华杰、何奕佳（待人工复核） |
| AI-40 | 2026-12-15 | 使用与部署、交付收尾（#41 / #43 / #20 证据整理） | AI 辅助编写部署说明、交付核对清单、Release 文案，核对 #20/#12/#13/#17/#18/#26 的仓库证据，更新 README 与 AI 记录 | `docs/使用与部署.md`、`docs/交付核对清单.md`、`docs/RELEASE_v1.0.md`、`README.md`、`docs/AI使用记录.md` | 本机实测：后端 62 项测试（1 项跳过）、前端 24 项单测与构建通过；部署文档按 H2 快速流程核对。M2 评审记录、最终贡献比例与人工签字不由 AI 代填 | 庞华杰（待复核） |
| AI-41 | 2026-12-15 | 实现核对 #64（#59/#61 后续） | AI 辅助修正 JSON 导入的规范化排序哈希与首次导入返回真实数据集，补 `ImportCanonicalizationTest`；将 `replaceState` 的 plan/choice 查询改为预加载映射、大数据批量写入改为 5000 行分块，补性能报告 §10 与数据库/接口文档；准备 M2 补评审记录待签字版 | `backend/src/main/java/com/zhongkao/admission/service/ImportService.java`、`backend/src/main/java/com/zhongkao/admission/repository/RunRepository.java`、`backend/src/test/java/com/zhongkao/admission/service/ImportCanonicalizationTest.java`、`docs/性能测试报告.md`、`docs/数据库设计.md`、`docs/接口清单.md`、`docs/meetings/2026-12-15-M2预测试补评审记录_待签字.md` | 本机 `mvnw -B verify`：63 tests，0 failures，1 skipped；P2 `execute` 全量 `loadState` 仍登记为后续性能项；M2 记录未开会、未签字，需组员真实确认 | 庞华杰（待复核） |

| AI-42 | 2026-12-15 | 3.7 四批断言补全 | AI 辅助按 #77 合并后的 Runner 解锁 S2EngineTest 中 @Disabled 的 A6–A10 断言，并更新 3.7 执行记录 | `backend/src/test/java/com/zhongkao/admission/engine/S2EngineTest.java`、`docs/testdata/3.7_断言测试用例.md` | 待何奕佳复核；本机 mvn test 65 项通过、0 跳过 | 何奕佳 |

| AI-43 | 2026-12-16 | 查询统计三项补强（#38 复测意见） | AI 辅助：新增 /runs/{runCode}/students 接口；统计页区分未录取人数与剩余名额并补末位考生同分序号；查询页展示全部考生并可展开未录取原因 | `backend/src/main/java/com/zhongkao/admission/web/RunController.java`、`RunService.java`、`StudentStatusView.java`、`frontend/src/views/QueryView.vue`、`StatsView.vue`、`stats.ts` | 待何奕佳复核；后端测试与前端 28 项单测通过 | 何奕佳 |

| AI-44 | 2026-12-18 | 设计报告定稿、#38 三项复测与 #42 演示材料同步 | Codex 辅助更新报告与文档，执行 main@d32c89c 的自动测试及 H2 + Edge 页面复测，按结果整理截图、证据和答辩稿 | `docs/设计报告.md`、`docs/复测记录_2026-12-18_练悦.md`、`docs/evidence/issue38-2026-12-18/`、`docs/images/2026-12-18-*.png`、`docs/演示材料/`、`README.md`、`docs/使用与部署.md`、`docs/交付核对清单.md` | 已实际运行：后端 66 项全过（0 跳过），前端 28 项通过且 build 成功，H2 + Edge 复测 9 项断言通过；待练悦本人复核确认，不代替 #38 负责人验收、人工预期、签字或贡献比例 | 练悦（待复核） |
| AI-45 | 2026-12-18 | #15 / #38 / #42：S2 日志口径、回归断言与个人答辩准备 | Codex 辅助核对远程 Issue、PR 及 #84 后源码，修订 C17 日志口径、补 S2EngineTest 批次级原因断言及个人答辩稿；未生成或代签正式人工预期 | `docs/testdata/S2_第三四批推演_庞延新.md`、`docs/testdata/S2_第三四批推演_复核表_庞延新.md`、`backend/src/test/java/com/zhongkao/admission/engine/S2EngineTest.java`、`docs/演示材料/庞延新_个人答辩讲稿与操作卡.md` | 定向 `mvnw -B -Dtest=S2EngineTest test` 9 项通过；基于 `main@d32c89c` 加本分支变更全量 `mvnw -B verify` 67 项通过（0 失败、0 错误、0 跳过），前端 `npm ci`、`npm run build` 与 28 项单测通过；待庞延新本人核实，#15 复核与 G2/G6 仍待真实确认 | 庞延新（待本人核实） |
| AI-46 | 2026-12-20 | S2 推演汇总封版（v1.0） | AI 辅助按庞延新独立推演与廖浩廷独立复核结果做文字汇总：原因码统一 BELOW_LINE、C17 改批次级日志口径、补复核完成说明 | `docs/testdata/S2_四批贯通_预期结果.md` | 由何奕佳提交；人工结论来自庞延新与廖浩廷的记录，M2 签字另行确认 | 何奕佳 |
| AI-47 | 2026-12-15 | 回归测试报告（6.1） | AI 辅助汇总 12 项必测场景与五项系统约束的自动化覆盖、滑档案例与已知限制 | `docs/回归测试报告.md` | 待何奕佳与组长复核；人工事项未代签 | 何奕佳 |
| AI-48 | 2026-12-15 | 滑档案例一独立复核台账（空白） | AI 辅助整理 S3_case1 的 A/B 两套逐轮台账骨架（只填输入列，结论留空）供何奕佳手工复核 | `docs/testdata/S3_case1/S3_case1_独立复核_何奕佳.md` | 空白台账，未填结论；待何奕佳手工复核并签字 | 何奕佳 |
| AI-49 | 2026-12-20 | PR #88～#93 合并后的状态同步 | AI 辅助协调 AI 记录编号与合并冲突，并将 README、交付核对清单、使用与部署、设计报告、演示材料中的测试数（66→67）、15 万四批性能与 MySQL 口径同步到合并后状态 | `README.md`、`docs/交付核对清单.md`、`docs/使用与部署.md`、`docs/设计报告.md`、`docs/演示材料/`、`docs/AI使用记录.md` | 待组长复核；不改人工推演、签字与贡献比例 | 庞华杰（待复核） |
| AI-50 | 2026-12-20 | 合并后双库复测及 #40、#42 资料维护 | Codex 辅助运行 `7757927` 后端及前端测试、Edge 双库联调与结果对比，校对设计报告和演示材料 | [#38 双库复测记录与附件](https://github.com/Longqc666/Student-Zhongkao-Admission-System/issues/38#issuecomment-7882630581)、设计报告、README、交付清单、演示材料 | 后端每种配置 67 项、前端 28 项、双库页面和接口各 85 项通过，19 组快照及 3 份 CSV 一致。待练悦本人和负责人复核 | 练悦（待复核） |
| AI-51 | 2026-12-20 | F-01 手工录入与修改 | Codex 辅助实现六类表单、已有版本草稿接口、校验与版本化保存，执行双库页面测试与自动回归并更新文档 | frontend/src/components/ManualDataPanel.vue、frontend/src/manualDraft.ts、后端 DatasetController、DatasetValidator、测试与使用文档 | H2/MySQL 每库 68 项后端测试、23 项手工流程检查通过；前端 30 项及构建通过；CSV 原路径 H2 85 项联调通过。待本人/组长核实 | 练悦（待复核） |
| AI-52 | 2026-12-20 | PR #95 合并后性能对比与文档状态同步 | AI 辅助合并 #95，并把性能报告 v1.5 §12 的 #83 前后控制变量结果、F-01 已合入与最新 68 项/30 项测试状态同步到 README、设计报告、交付清单、使用与部署、回归报告和演示材料 | `README.md`、`docs/交付核对清单.md`、`docs/使用与部署.md`、`docs/设计报告.md`、`docs/回归测试报告.md`、`docs/演示材料/`、`docs/AI使用记录.md` | 待组长复核；不改人工签字、贡献比例与测试结论来源 | 庞华杰（待复核） |

| AI-53 | 2026-12-20 | 回归测试报告 v0.3 | AI 辅助纳入 12-20 双库独立回归、#94 F-01 手工录入测试结果与 #95 优化前后性能对比 | `docs/回归测试报告.md` | 待何奕佳与组长复核；人工事项未代签 | 何奕佳 |
| AI-54 | 2026-12-20 | #33 录取明细流式 CSV 导出 | AI 辅助新增 GET /runs/{runCode}/admissions/export 流式导出、前端查询页导出按钮与导入集成测试 | `backend/src/main/java/com/zhongkao/admission/repository/RunRepository.java`、`RunService.java`、`RunController.java`、`frontend/src/views/QueryView.vue`、`backend/src/test/java/com/zhongkao/admission/ExportIntegrationTest.java` | 待何奕佳复核；后端 69 项、前端 30 项通过 | 何奕佳 |
| AI-55 | 2026-12-20 | 个人答辩讲稿与操作卡（#42） | AI 辅助整理何奕佳个人讲稿、现场操作卡与问答要点 | `docs/演示材料/何奕佳_个人答辩讲稿与操作卡.md` | 待何奕佳核实用于彩排 | 何奕佳 |
| AI-56 | 2026-12-20 | 查询页批次筛选与学校总体统计 | AI 辅助在 QueryView 增加批次筛选（第 1～4 批录取/未录取）；在 stats.ts 增加 summarizeSchools 并在 StatsView 展示学校总体统计表 | `frontend/src/views/QueryView.vue`、`frontend/src/stats.ts`、`frontend/src/views/StatsView.vue`、`frontend/src/stats.test.ts` | 待何奕佳复核；前端 32 项单测与 build 通过 | 何奕佳 |
| AI-57 | 2026-12-21 | 十五万考生投档、查询性能与前端交互 | Codex 辅助实现分数分桶、分批增量写入、统计聚合、分页索引、固定表头以及筛选与执行反馈 | `backend/`、`frontend/` 与 S2 回归断言 | 待庞延新及组员复核。实测数据和环境以交接包中的原始记录为准 | 庞延新（待本人核实） |

## 3. 使用边界说明

- 本周 AI 仅参与**文档整理、交叉检查、环境核查与任务登记**，未生成录取规则代码、测试结果或人工预期，因此不涉及“预期造假”风险。
- 需求清单中所有规则均注明任务书来源；冲突项（第一批“达到/高于”、结转只转第三批等）已由决策记录显式裁定，不采用“AI 自行解释”的默认值。
- 环境数据（JDK、Node、MySQL、路径等）为 2026-11-19 本机实测值，不是推测值；换机后须重新核对并更新 ENV-01 §3.2。
- 后续编码阶段如使用 AI 生成代码或测试，须逐条登记，并在 PR 中说明；AI 生成的测试必须实际运行通过，不得以“看起来正确”替代执行结果。
- AI-09 的 SQL 与对账脚本由 AI 起草，但**建表、幂等复跑、对账自测的结论均为本机实际执行所得**（MySQL 8.0.44，输出见 `docs/数据库设计.md` §6.3、§8.3）；自测本身还暴露出 `chk_school_seq` 误拦初中学校的约束缺陷，已修正并重跑，可作为“实测而非推测”的证据。

## 4. 变更记录

| 版本 | 日期 | 变更内容 | 变更人 |
| --- | --- | --- | --- |
| v0.1 | 2026-11-19 | 初版：建立记录规则并登记第 1 周 6 条使用记录 | 庞华杰 |
| v0.2 | 2026-12-01 | 补登 AI-07、AI-08（第二批设计与 S1 场景推演），并标注人工预期未完成 | 廖浩廷 |
| v0.3 | 2026-12-01 | 补登 AI-09（数据建模与持久化）、AI-10（1.3 环境基线补充）；编号顺延以避开已在 v0.2 占用的 AI-07/AI-08 | 彭靖毅 |
| v0.4 | 2026-12-02 | 按 PR #49 评审意见修正 AI-09 的实测数字（14 表 / 26 外键 / 45 非主键索引，与 `docs/数据库设计.md` §8.3 一致），AI-10 补注 PR #50 中「AI-08」引用的对应关系 | 彭靖毅 |
| v0.3 | 2026-12-02 | 补登 AI-11、AI-12（场景清单、S2 输入与推演草稿）；编号从 AI-09/AI-10 顺延，避开 #49 已占用的编号 | 何奕佳 |
| v0.6 | 2026-12-08 | 登记 AI-16：余额同步设计（3.5）与索引说明（4.5）；补 2026-12-08 的 EXPLAIN 实测结果；编号顺延避开 AI-11～AI-15 | 彭靖毅 |
| v0.7 | 2026-12-08 | 补登 AI-18（接口清单 v0.1），标注待复核、未实现未测试 | 庞华杰 |
| v0.8 | 2026-12-08 | 补登 AI-19（3.7 断言测试用例骨架），编号顺延避开已占用的 AI-16～AI-18 | 何奕佳 |
| v0.9 | 2026-12-08 | 补登 AI-20（后端按 #49 表结构迁移）；标注 MySQL 生产迁移待复测 | 庞华杰 |
| v1.0 | 2026-12-08 | 合并 #60 时登记 AI-21（公共投档组件），编号顺延避开 AI-19/AI-20；工程骨架复用 main 已有实现 | 庞华杰 |
| v1.1 | 2026-12-08 | 补登 AI-22（CSV 导入接口与幂等）；标注 #22 联调待练悦复核 | 庞华杰 |
| v1.2 | 2026-12-08 | 登记 AI-23（虚构数据生成器与本机验证） | 练悦（待复核） |
| v1.3 | 2026-12-08 | 登记 AI-25（设计报告框架与 README 同步） | 练悦（待复核） |
| v1.5 | 2026-12-08 | 登记 AI-27（前端骨架：路由、API 层、数据版本共享状态） | 何奕佳 |
| v1.4 | 2026-12-08 | 登记 AI-26（前端数据管理与 CSV 导入） | 练悦（待复核） |
| v1.6 | 2026-12-13 | 登记 AI-29（查询页与统计页）；AI-28 预留给 S2 断言测试分支 | 何奕佳 |
| v1.7 | 2026-12-14 | 登记 AI-30（#73 评审修复） | 何奕佳 |
| v1.8 | 2026-12-15 | 登记 AI-35（第三、第四批投档、联调和滑档案例二）；编号与在审 PR 核对后沿用，版本号避开 #71/#72（v1.6）与 #73（v1.7）顺延至 v1.8 | 庞延新（待复核） |
| v1.9 | 2026-12-15 | 补登 AI-36（第二批补充回归测试、S3 案例二独立复核、PR #77 复核意见）；测试本地实测通过，案例二复核差异 0 处 | 廖浩廷 |
| v1.10 | 2026-12-15 | 补登 AI-37（S2 四批贯通独立复核、庞延新三四批记录核对与 4 处口径/表述差异）；本地 `FourBatchIntegrationTest` 实测通过 | 廖浩廷 |
| v1.11 | 2026-12-14 | 登记 AI-31（投档执行页与 CSV 导出） | 何奕佳 |
| v1.12 | 2026-12-15 | 登记 AI-32（#75 联调修复） | 何奕佳 |
| v1.13 | 2026-12-15 | 登记 AI-33（四批执行前端接入） | 何奕佳 |
| v1.14 | 2026-12-13 | 登记 AI-38（设计报告阶段完善与本机验证） | 练悦（待复核） |
| v1.15 | 2026-12-13 | 登记 AI-28（S2 引擎断言与前两批执行记录） | 何奕佳 |
| v1.16 | 2026-12-15 | 登记 AI-39（滑档案例一数据、页面、测试与截图）；标注人工预期待签 | 庞华杰（待复核） |
| v1.17 | 2026-12-15 | 登记 AI-40（使用与部署、交付核对、Release 文案与 README 同步）；核对最终测试计数 | 庞华杰（待复核） |
| v1.18 | 2026-12-15 | 登记 AI-41（#64 导入规范化哈希/运行态批量写入优化与 M2 补评审记录准备） | 庞华杰（待复核） |
| v1.19 | 2026-12-15 | 登记 AI-42（3.7 四批断言补全） | 何奕佳 |
| v1.20 | 2026-12-16 | 登记 AI-43（#38 三项查询统计补强） | 何奕佳 |
| v1.21 | 2026-12-18 | 登记 AI-44（设计报告定稿、#38 三项复测与 #42 演示材料同步） | 练悦（待复核） |
| v1.22 | 2026-12-18 | 登记 AI-45（S2 日志口径、回归断言与个人答辩辅助）；编号顺延避开 #88 在审占用的 AI-44 | 庞延新（待本人核实） |
| v1.23 | 2026-12-20 | 登记 AI-46（S2 汇总裁决封版）；编号顺延，避免与 #88 的 AI-44、#89 的 AI-45 重复 | 何奕佳 |
| v1.24 | 2026-12-20 | 登记 AI-47（回归测试报告）；编号顺延避免与既有 AI-44～AI-46 重复 | 何奕佳 |
| v1.25 | 2026-12-20 | 登记 AI-48（案例一独立复核空白台账） | 何奕佳 |
| v1.26 | 2026-12-20 | 更新回归测试报告 v0.2，纳入 #87 复测与 #85/#89 测试数字 | 何奕佳 |
| v1.27 | 2026-12-20 | 登记 AI-49（PR #88～#93 合并后状态同步与 AI 记录编号协调） | 庞华杰（待复核） |
| v1.28 | 2026-12-20 | 登记 AI-50（合并后双库复测及报告、演示材料更新） | 练悦（待复核） |
| v1.29 | 2026-12-20 | 登记 AI-51（F-01 手工录入、修改与双库验证） | 练悦（待复核） |
| v1.30 | 2026-12-20 | 登记 AI-52（#95 合并后性能对比与文档状态同步） | 庞华杰（待复核） |
| v3.0 | 2026-12-20 | 登记 AI-53（回归测试报告 v0.3） | 何奕佳 |
| v3.1 | 2026-12-20 | 登记 AI-54（#33 流式导出） | 何奕佳 |
| v3.2 | 2026-12-20 | 登记 AI-55（个人答辩讲稿） | 何奕佳 |
| v3.3 | 2026-12-20 | 登记 AI-56（查询页批次筛选与学校总体统计） | 何奕佳 |
| v3.4 | 2026-12-21 | 登记 AI-57（十五万考生性能与页面交互优化） | 庞延新（待核实） |
