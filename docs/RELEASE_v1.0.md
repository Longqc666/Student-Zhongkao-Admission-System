# v1.0 简化广州中考公办高中录取模拟系统

课程设计交付版本，对应任务书简化规则与六周开发计划。

## 本次交付内容

- **数据与校验**：六个 CSV 的只校验、正式导入、`importRequestId` 幂等、失败整批回滚与文件/行/字段定位。
- **四批投档**：第一批自主招生、第二批名额分配（初中名额隔离）、第三批与第四批统招；梯度、志愿轮次、同分序号规则；第一、二批余额结转与对账。
- **查询、统计与导出**：录取名单查询、计划余额、结转流水、最低录取分、末位考生、完成率、分数分布和计划统计 CSV 导出。
- **滑档对照**：内置滑档案例一（某批次未录取）与案例二（全部批次未录取），支持仅调整目标考生志愿的完整重投对照。
- **文档与测试**：需求/规则、决策记录、数据库与接口设计、核心算法、使用与部署说明、交付核对清单、S1/S2/S3 测试材料、性能测试报告与自动化测试。
- **可复现数据**：`scripts/` 提供虚构数据生成器与 S2/S3 样例流程。

## 验证摘要（2026-12-15）

| 项目 | 结果 |
| --- | --- |
| 后端 `.\mvnw.cmd -B verify` | 63 项测试，0 失败，1 项跳过 |
| 前端 `npm run test:unit` | 24 项通过 |
| 前端 `npm run build` | 成功 |
| 四批运行与对账 | 集成测试通过，对账 0 差异 |
| 滑档案例一/二 | 对照页面与集成测试均通过 |
| 15 万规模性能 | 两批运行端到端约 183 秒，对账 0 差异 |

## 已知限制与待人工确认

- 15 万规模性能结论目前覆盖两批运行，四批完整规模待复测。
- S1/S2 的人工预期与独立复核、M2 评审记录、最终贡献比例和答辩分工仍需组员按 DEC-10 人工确认，AI 不代签。
- 设计报告为阶段稿，最终版由 #40 定稿。
- 默认 H2 内存库重启清空；正式持久化请使用 MySQL 8.0。
- 系统没有登录/权限控制，仅用于课程教学模拟与本地演示。

## 相关入口

- [使用与部署说明](https://github.com/Longqc666/Student-Zhongkao-Admission-System/blob/main/docs/使用与部署.md)
- [交付核对清单](https://github.com/Longqc666/Student-Zhongkao-Admission-System/blob/main/docs/交付核对清单.md)
- [设计报告](https://github.com/Longqc666/Student-Zhongkao-Admission-System/blob/main/docs/设计报告.md)
- [性能测试报告](https://github.com/Longqc666/Student-Zhongkao-Admission-System/blob/main/docs/性能测试报告.md)
- [AI 使用记录](https://github.com/Longqc666/Student-Zhongkao-Admission-System/blob/main/docs/AI使用记录.md)
