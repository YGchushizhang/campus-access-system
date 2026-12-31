# 06 测试计划配套测试数据样本

由 `项目/tools/gen_test_data.py` 生成（固定种子 20261230，全部模拟数据，无真实个人信息）。列顺序与后端 `ImportService.precheckRecords` / `precheckPersons` 一致，CSV 为 UTF-8 with BOM，可直接上传。

| 文件 | 行数（不含表头） | 关联用例 / 条款 | 预期 |
| --- | --- | --- | --- |
| `import_records_10000.csv` | 10000 | AC-06、FR-09、06 §2.3 | 9990 成功、10 失败，错误行号见下表 |
| `report_events_10000.csv` | 10000 | AC-05、NFR-03、NFR-08 | 9900 个唯一事件号 + 100 条重复，落库 9900 条 |
| `report_events_10000.json` | 10000 条 JSON 数组 | `/api/open/events/batch`、Postman 接口用例 | 同上，用于批量上报 |
| `repeat_eventid_100.csv` | 200 | AC-05、08 V-5 | 100 个事件号各出现 2 次，第 2 次 `duplicate=true` |
| `unmatched_50.csv` | 50 | AC-07、FR-11 | 人员标识 `UNKNOWN-9001~9050`，导入后进入待认领 |
| `persons_1000.csv` | 1000 | AC-04、FR-06 | 997 成功、3 失败，错误行号见下表 |

## 故意错误行号（1-based，不含表头）

- `import_records_10000.csv`：100 事件唯一号缺失；500 设备未登记；1000 时间格式错误；2000 方向不合法；3000 通行方式不合法；4000 失败原因不合法；5000 文件内事件号重复；6000 抓拍地址超长；7000 事件号超长；9000 设备已停用（DEV012）。
- `persons_1000.csv`：120 姓名缺失；340 人员类别不合法；780 门禁卡号与第 10 行重复。

## D4 核对齐套（2026-12-31）

执行 `python 项目/tools/check_testdata.py` 校验文件齐套性、表头与导入接口列序、行数、错误行号、100 条重复事件号与 50 条未匹配口径：**19/19 项通过**。结论见 [docs/模拟数据说明.md](../../docs/模拟数据说明.md) §4.1。

## 重新生成与复核

```bash
python 项目/tools/gen_test_data.py --out-dir 项目/testdata
python 项目/tools/check_testdata.py --out-dir 项目/testdata
```

说明：数据时间窗相对执行时刻生成；若时间跨度超出查询默认 7 天，查询用例需显式指定时间范围。错误清单中的行号以导入接口返回的 `row` 字段为准（不含表头）。
