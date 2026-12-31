# 测试产物目录（WBS 4.1 / 06 测试计划）

| 目录 / 文件 | 内容 | 关联条款 |
| --- | --- | --- |
| `cases/测试用例清单.csv` | 100 条用例完整字段（编号、类别、模块、关联 FR/NFR/AC、前置条件、步骤、预期、优先级、高风险、执行状态） | 06 §3 / §7 |
| `cases/测试用例清单.md` | 100 条用例速览表 | 06 §7 |
| `defects/缺陷清单.md` | DEF- 编号、等级与处理时效口径；D4 已登记 DEF-001（严重）、DEF-002（一般）并回归关闭 | 06 §3 / §5 |
| `jmeter/*.jmx` | NFR-01 组合查询、NFR-02 导出、NFR-03 50 并发上报 3 份压测脚本 | 03 表 5、06 §5 |
| `postman/campus-access.postman_collection.json` | Postman v2.1 接口用例集合（7 组 41 请求，含 12 例越权矩阵） | 04 §5、06 §3 |

## 与相关产物的关系

- 测试数据样本：`项目/testdata/`（由 `项目/tools/gen_test_data.py` 生成，说明见 `docs/模拟数据说明.md`）
- 后端单元测试：`项目/backend/src/test/java/...`（`mvn test` 执行）
- 用例清单生成：`python 项目/tools/gen_test_cases.py`（100 条 / 高风险 24 条，口径与 06 §7 一致）

## JMeter 执行约定

```bash
jmeter -n -t 项目/tests/jmeter/NFR01_query_perf.jmx -l 项目/tests/jmeter/results/NFR01_query_result.csv -JBUILD_LABEL=...
jmeter -n -t 项目/tests/jmeter/NFR02_export_perf.jmx -l 项目/tests/jmeter/results/NFR02_export_result.csv
jmeter -n -t 项目/tests/jmeter/NFR03_report_50threads.jmx -l 项目/tests/jmeter/results/NFR03_report_result.csv
```

- 变量在脚本「User Defined Variables」中声明：`BASE_URL`、`AUTH_COOKIE`、`DEVICE_CREDENTIAL`、`START_TIME`、`END_TIME`。
- 会话 Cookie 与设备凭证通过 `-J` 参数或执行前临时替换注入，**不得写入仓库**。
- 执行结果 CSV 保存到 `项目/tests/jmeter/results/`（该目录被 `.gitignore` 忽略），汇总统计与结论填写到 07 测试报告。

## 执行顺序建议

1. G4 准入核验通过（06 §4 四项全满足）。
2. 后端单元测试：`cd 项目/backend && mvn test`。
3. Postman 接口用例与越权矩阵（先 01 认证获取 `authCookie`，再按角色切换执行 02 越权矩阵）。
4. JMeter 性能压测（NFR-01 → NFR-02 → NFR-03），按 02 RK-07 记录实际数据量。
5. 功能 / 安全合规用例按 `cases/测试用例清单.csv` 逐条执行，缺陷登记至 `defects/缺陷清单.md`，结论汇总至 07 测试报告。
