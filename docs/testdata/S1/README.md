# S1 导入样例

本样例供 #22 导入接口评审和联调。数据取自 [S1 输入稿 v0.1](https://github.com/Longqc666/Student-Zhongkao-Admission-System/blob/111e8286da01e93b2da16bcc67734fea461456b0/docs/testdata/S1_第二批隔离_输入.md)，CSV 字段参考 [数据库设计 §9](https://github.com/Longqc666/Student-Zhongkao-Admission-System/blob/55bf6776971fb8b427c1cc99fbfec877c6ffbfe4/docs/数据库设计.md#9-与导入模块22的字段约定)，接口行为按 [12 月 1 日确认口径](https://github.com/Longqc666/Student-Zhongkao-Admission-System/pull/52#issuecomment-7303676910) 与 [总额行校验说明](https://github.com/Longqc666/Student-Zhongkao-Admission-System/pull/52#issuecomment-7303709944) 执行。

| 文件 | 数据行 | 用途 |
| --- | ---: | --- |
| [school.csv](./school.csv) | 4 | 学校，含两所高中与两所初中 |
| [student.csv](./student.csv) | 5 | 虚构考生及其分数、同分序号 |
| [plan.csv](./plan.csv) | 8 | 6 条实际计划与 2 条第二批总额校验行 |
| [qualification.csv](./qualification.csv) | 0 | 合法的空资格表，保留表头 |
| [choice.csv](./choice.csv) | 6 | 志愿按业务编号引用考生与目标高中 |
| [rule_param.csv](./rule_param.csv) | 1 | 创建运行的参数参考，可随包提供，导入接口忽略 |

## 导入与创建运行

- `POST /api/v1/imports/validate` 和 `POST /api/v1/imports` 读取前五张 UTF-8 CSV。读取各文件的 `year` 字段，同一数据版本内所有带年度的记录必须同年，混合年度按 `INVALID_INPUT` 拒绝。
- 第二批总额行须同时满足 `batch=2`、`category=QUOTA`、`junior_school_no` 为空和 `control_line` 为空。每校子计划合计必须等于总额；有子计划但缺少总额行也应报错。总额行参与 V-08 校验和数据版本计算，写库时只保存 6 条实际计划。本样例 A 校为 4 = 1 + 3，B 校为 2 = 1 + 1。
- 高中当年有第二批计划、考生所属初中没有对应子计划时，导入返回警告并保留志愿，投档时解析子计划并记录 `NO_SUB_PLAN`。高中当年没有该批计划时，导入报错并拒绝整批。志愿保存目标高中关系，子计划在投档时解析。
- 创建运行时，把导入返回的数据版本和运行参数传给 `POST /api/v1/runs`。参数参考 `rule_param.csv`，接口校验 `g1 >= l`、`delta > 0` 和 `maxScore >= g1`。

S1 创建运行的请求示例：

```json
{
  "dataVersion": "<导入返回的数据版本>",
  "g1": 720,
  "delta": 40,
  "l": 600,
  "maxScore": 810
}
```

CSV 转换与字段核对使用了 AI 辅助。人工推演和签字由组员完成，HTTP 接口与落库结果待联调。
