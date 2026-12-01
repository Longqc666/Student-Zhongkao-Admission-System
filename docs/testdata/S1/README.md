# S1 导入样例 · PR #49 对齐版

本样例供 #22 导入接口评审和联调。原始数据采用 [S1 输入稿 v0.1](https://github.com/Longqc666/Student-Zhongkao-Admission-System/blob/111e8286da01e93b2da16bcc67734fea461456b0/docs/testdata/S1_第二批隔离_输入.md)，字段参考 [数据库设计 §9](https://github.com/Longqc666/Student-Zhongkao-Admission-System/blob/5de8d30b24d36d91f79b3e907378b1df18cfe331/docs/数据库设计.md#9-与导入模块22的字段约定) 和 [建表脚本](https://github.com/Longqc666/Student-Zhongkao-Admission-System/blob/5de8d30b24d36d91f79b3e907378b1df18cfe331/backend/src/main/resources/db/migration/V1__init_schema.sql)。状态为评审候选。

| 文件 | 数据行 | 用途 |
| --- | ---: | --- |
| [school.csv](./school.csv) | 4 | 两所高中和两所初中合用学校表 |
| [student.csv](./student.csv) | 5 | 虚构考生，保留原表分数与同分序号 |
| [plan.csv](./plan.csv) | 8 | 4 条第二批子计划、2 条第三批计划、2 条第二批总额校验行 |
| [qualification.csv](./qualification.csv) | 0 | S1 无自招资格数据，保留表头 |
| [choice.csv](./choice.csv) | 6 | 按目标高中及考生所属初中匹配第二批子计划 |
| [rule_param.csv](./rule_param.csv) | 1 | 接口评审用参数样例：年度 2026，L=600，G1=720，Δ=40，最高分 810 |

第二批总额行编码为 `batch=2, category=QUOTA` 且初中编号、控制线留空。A、B 两校总额分别为 4 和 2，仅用于 V-08 比对子计划合计。导入解析后只写入 6 条实际计划。实际第二批子计划必须填写初中和控制线，第三批两列留空。S1 原表计划编号可通过高中、批次和初中组合对应。

## 接口评审需要确认

1. 是否接受上述总额行编码、空资格表和 CSV 文件名。运行参数可按 `rule_param.csv` 的字段对照，实际提交方式由 #13 确认。
2. 高中有第二批计划、考生所属初中没有对应子计划时，建议返回警告并保留志愿，`resolved_plan_id` 留空。投档阶段记录 `NO_SUB_PLAN`。若目标高中在该年度没有相应批次计划，则按无效志愿拒绝。这是 #22 待确认的业务边界，S1 正常输入本身不触发。

人工推演和签字由组员完成。此包由 AI 辅助转换，后续提交 PR 时登记 AI 使用记录。
