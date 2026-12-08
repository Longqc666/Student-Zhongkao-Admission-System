# 虚构招生数据生成器

本脚本按 [#27](https://github.com/Longqc666/Student-Zhongkao-Admission-System/issues/27) 生成可复现的公办高中录取模拟输入。使用 Python 3.10 及以上和标准库。数据由脚本生成，学校和考生名称均使用模拟编号。

## 运行

在仓库根目录运行。输出目录须为新目录，默认规模为 500 所初中、150 所高中和 150,000 名考生。Windows 可将命令里的 `python` 换成 `py`。

```powershell
python scripts/generate_synthetic_data.py --output data/small --seed 20261208 --students 240 --junior-schools 6 --high-schools 8
python scripts/generate_synthetic_data.py --output data/full --seed 20261208
python -m unittest discover -s scripts -v
```

`--help` 列出可配置项。默认年度为 2026，分数上限为 810，第一梯度线为 720，梯度差为 40，最低控制线为 600。`--seat-percent` 控制总招生名额占考生数的比例，默认 70%，小样本至少为每所高中分配一个名额。`--quota-feeders` 控制每所高中二批分配涉及的初中数上限，默认 16。

输出包含 [S2 同格式的六个 CSV](../docs/testdata/S2/) 和 `manifest.json`。清单保存生成器格式版本、全部参数、每个 CSV 的数据行数和 SHA-256。用同一代码版本、Python 版本、配置和种子生成至两个目录，可以比较两份清单和文件内容。导入时只提交六个 CSV，清单用于复现和核对。

## 数据与规则

- 名额按学校分配。第三批高中按 [DEC-02](../docs/决策记录.md#dec-02-招生计划分解与取整) 拆分总计划，自招资格学校取整分配 10%，二批取整分配 50%，剩余全部归第三批。第四批高中只设置第四批名额。
- 二批名额分给不同初中。每个有子计划的高中有一条 `QUOTA` 总额行，初中编号和控制线留空，子计划名额之和等于总额。第一、二批实际计划控制线在最低控制线与第一梯度线之间，第三、四批使用全市最低控制线。
- 总分按有界的模拟分布生成，同分组内同分序号从 1 递增。志愿抽样限定在本批有计划的高中，二批进一步限定到考生所属初中。每批志愿允许少填或留空，序号从 1 连续递增。同一高中自招考核排名连续且唯一。
- 学校容量、分数和志愿偏好是教学模拟参数。四批投档、余额冗余同步及对账使用后端的运行流程。

## 导入校验实测

2026-12-08 使用 Python 3.10.4、Java 21 和本机 H2 测试库验证，后端为 `main` 的 `5a27e1a`。

| 数据规模 | CSV 内容 | 接口结果 |
| --- | --- | --- |
| 小样本 | 14 所学校、240 名考生、1,360 条志愿 | 只校验和正式导入均为 HTTP 200，0 错误、0 警告。正式导入后数据集列表显示 240 名考生、8 所高中和 46 条实际投档计划。 |
| 15 万规模 | 650 所学校、150,000 名考生、1,112,392 条志愿。六个 CSV 合计约 39 MiB。 | 只校验为 HTTP 200，0 错误、0 警告，接口统计 1,279,795 条归一化记录。数据集列表仍只有小样本。 |

全量数据生成两次，六个 CSV 的 SHA-256 一致。两种规模都独立检查了计划拆分、二批总额守恒、同分序号、自招排名及志愿合法性。全量正式写库、四批投档和余额对账留待端到端压测。

若使用本机后端复验全量只校验，启动时可传入 `--spring.servlet.multipart.max-file-size=64MB --spring.servlet.multipart.max-request-size=80MB`，以容纳约 31 MiB 的志愿文件及六文件请求。上述实测使用本机 H2、Java `-Xmx3g` 和该上传配置。

```powershell
curl.exe -sS http://localhost:8080/api/v1/imports/validate `
  -F "importRequestId=issue27-full-validate" `
  -F "files[]=@data/full/school.csv" `
  -F "files[]=@data/full/student.csv" `
  -F "files[]=@data/full/plan.csv" `
  -F "files[]=@data/full/qualification.csv" `
  -F "files[]=@data/full/choice.csv" `
  -F "files[]=@data/full/rule_param.csv"
```
