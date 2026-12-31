# 基于 SpringBoot 和 Vue3 的校园门禁通行记录查询系统的设计与实现

校园门禁通行记录查询系统实训项目，包含完整流程文档、SpringBoot 后端、Vue3 前端、MySQL 初始化与模拟数据脚本。

## 项目结构

```text
.
├── 01_项目立项报告.docx ~ 08_部署方案与运维手册Runbook.docx   # 流程文档
├── 团队分工与职责说明.docx
├── docs/
│   ├── openapi.yaml                 # OpenAPI 3.0.3 冻结接口契约
│   ├── 接口文档.md                  # 接口说明与联调约定
│   ├── 开发规范.md                  # 分支、提交、走查与静态检查规范
│   ├── 代码走查记录.md              # 代码走查记录/模板
│   ├── G2-G3评审记录.md             # G2 需求确认与 G3 设计评审记录
│   ├── SRS测试负责人校对与签署.md   # 03 SRS 测试负责人 D3 校对与签署确认
│   ├── 模拟数据说明.md              # WBS 3.2 数据规模、异常构成与生成方式
│   ├── 演示脚本.md                  # WBS 5.2 验收演示脚本
│   ├── 演示PPT/演示PPT.pptx         # WBS 5.2 验收演示 PPT（9 页）
│   ├── 部署验证与回滚演练记录.md    # 08 §3 V-1～V-6 与回滚演练留档模板
│   └── templates/                   # 07 测试报告 / 09 交付验收报告模板（07：D4、09：D7 据实填写）
├── 项目/
│   ├── backend/                     # SpringBoot 3.3.5 + MyBatis-Plus 后端（含 src/test 单元测试）
│   ├── frontend/                    # Vue3 + Vite + Element Plus 前端
│   ├── sql/                         # schema.sql / base_data.sql / mock_data.sql
│   ├── testdata/                    # 1 万导入 / 1 万上报 / 100 重复 / 50 未匹配 / 1000 人员样本
│   ├── tests/                       # 100 条用例清单、缺陷清单、JMeter、Postman
│   ├── scripts/                     # backup / start / stop / rollback / verify 一键脚本
│   └── tools/                       # gen_mock_data.py / gen_test_data.py / gen_test_cases.py / static_check.py
├── .editorconfig
└── .github/pull_request_template.md
```

## 环境要求

- JDK 17+（本机实测 JDK 21）
- Maven 3.9+
- MySQL 8.x（utf8mb4）
- Node.js 18+（本机实测 22）

## 快速启动

1. 初始化数据库（在项目根目录执行，按实际环境替换 `<DB_USER>`，启动前必须通过环境变量设置 `<DB_PASSWORD>`）：

```bash
mysql -h 127.0.0.1 -u<DB_USER> -p --default-character-set=utf8mb4 < 项目/sql/schema.sql
mysql -h 127.0.0.1 -u<DB_USER> -p --default-character-set=utf8mb4 < 项目/sql/base_data.sql
mysql -h 127.0.0.1 -u<DB_USER> -p --default-character-set=utf8mb4 < 项目/sql/mock_data.sql
```

2. 启动后端（8081 端口）：

```bash
cd 项目/backend
DB_USER=<DB_USER> DB_PASSWORD=<DB_PASSWORD> mvn -q -DskipTests package
DB_USER=<DB_USER> DB_PASSWORD=<DB_PASSWORD> java -jar target/campus-access-1.0.0.jar
```

3. 启动前端（5173 端口）：

```bash
cd 项目/frontend
npm install --no-audit --no-fund
npm run dev -- --host 127.0.0.1 --port 5173
```

浏览器访问 `http://127.0.0.1:5173`。演示账号名称为 `admin`、`security`、`counselor`、`auditor`，演示口令按 08 部署手册在启动前确认，仓库不保存明文口令。

### 一键启动 / 停止 / 备份 / 回滚 / 验证（WBS 5.1）

设置环境变量后直接用脚本完成初始化、启动、备份、回滚与验证（详见 [项目/scripts/README.md](项目/scripts/README.md)，对齐 08 Runbook §2～§4）：

```bash
export DB_USER=<DB_USER>
export DB_PASSWORD=<DB_PASSWORD>

bash 项目/scripts/start.sh --skip-backup   # 首次部署：初始化 + 构建 + 启动前后端 + 探活
bash 项目/scripts/verify.sh                # 部署后验证 V-1～V-6 并留档
bash 项目/scripts/backup.sh                # 数据库与 exports/reports 备份
bash 项目/scripts/rollback.sh              # 停服 → 恢复最近备份 → 重启 → 验证
bash 项目/scripts/stop.sh                  # 停止前后端进程
```

所有敏感配置仅通过环境变量注入，脚本与仓库不含明文口令或设备凭证。

## 配置说明

- 数据库账号与口令：通过环境变量 `DB_USER`、`DB_PASSWORD` 注入，`application.yml` 不提供明文默认口令。
- 已有库升级：执行 `项目/sql/migration_20261229.sql` 新增归档表、对账待处理表与 `archive_retention_months` 参数；全量重建则按上面的 `schema.sql → base_data.sql → mock_data.sql` 执行。
- 数据目录：`APP_DATA_DIR`（默认 `./data`），导出文件位于 `exports/`，日报位于 `reports/`。
- 业务参数：在 `sys_param` 表与「数据字典与参数」页面维护（查询默认/最大跨度、导出同步门槛、日志保留、日报开关等）。
- 归档与保留：通行记录在线保留最近 `archive_retention_months`（默认 12）个月，每月 1 日 01:30 自动归档到 `pass_record_archive`，在线查询可回溯 12 个月；操作/登录日志每日 02:00 归档超过 `log_retain_days`（默认 180，且不得低于 180）天的记录到对应归档表。可手动调用 `/api/ingest/archive/run`、`/api/logs/archive/run` 补跑。
- 性能与一致性：通行记录列表用延迟关联分页、导出用游标分批；对账缺失时段写入 `reconcile_pending` 并可通知/处理；导入预校验结果 30 分钟过期；字典引用保护与人员证号有效期内唯一校验已生效。设计补充见 `docs/04-05设计补充_归档_索引_分页.md`。
- 模拟数据重新生成：`python tools/gen_mock_data.py --out 项目/sql/mock_data.sql`（在项目根目录执行，生成 240 人、约 5400～5500 条通行记录（按生成时刻浮动）、70 条异常、50 条待认领）。

## 接口契约与开发规范

- 接口冻结契约：[docs/openapi.yaml](docs/openapi.yaml)（v1.2.1，2026-12-31 冻结，OpenAPI 3.0.3）
- 接口说明：[docs/接口文档.md](docs/接口文档.md)
- 开发与提交规范：[docs/开发规范.md](docs/开发规范.md)
- 代码走查记录：[docs/代码走查记录.md](docs/代码走查记录.md)
- G2/G3 评审记录：[docs/G2-G3评审记录.md](docs/G2-G3评审记录.md)

提交前执行静态检查与单元测试：

```bash
python 项目/tools/static_check.py
cd 项目/backend && mvn test
```

## 测试与验证产物（WBS 3.2 / 4.1）

- 模拟数据与样本：[docs/模拟数据说明.md](docs/模拟数据说明.md)、[项目/testdata/README.md](项目/testdata/README.md)；生成脚本 `python 项目/tools/gen_test_data.py`。
- 测试用例与缺陷清单：100 条用例（功能 68 / 接口 18 含 12 例越权 / 性能 6 / 安全合规 8，高风险 24），清单生成 `python 项目/tools/gen_test_cases.py`；详见 [项目/tests/README.md](项目/tests/README.md)。
- 后端单元测试：`项目/backend/src/test/java/...`（18 项，`mvn test` 全部通过）。
- 性能与接口脚本：JMeter 3 份（`项目/tests/jmeter/*.jmx`）、Postman 集合 1 份（7 组 41 请求）。
- 部署与演练留档：[docs/部署验证与回滚演练记录.md](docs/部署验证与回滚演练记录.md)（V-1～V-6 与 DR-001 模板，待实际部署后据实填写并附证据编号）。
- 演示材料：[docs/演示脚本.md](docs/演示脚本.md)、[docs/演示PPT/演示PPT.pptx](docs/演示PPT/演示PPT.pptx)。

## 流程文档

- [01 项目立项报告](<./01_项目立项报告.docx>)
- [02 项目计划](<./02_项目计划.docx>)
- [03 需求规格说明书（SRS）](<./03_需求规格说明书SRS.docx>)
- [04 系统设计文档](<./04_系统设计文档.docx>)
- [05 架构决策记录（ADR）](<./05_架构决策记录ADR.docx>)
- [06 测试计划](<./06_测试计划.docx>)
- [08 部署方案与运维手册（Runbook）](<./08_部署方案与运维手册Runbook.docx>)
- [团队分工与职责说明](<./团队分工与职责说明.docx>)

> 07 测试报告已于 D4（12-31）产出正式版（100 条用例执行 98 条、通过 98 条，2 条顺延 D5 回归；NFR-01～03 实测达标；DEF-001/DEF-002 已修复回归关闭）；09 交付验收报告按项目计划在 D7（2027-01-06）验收后据实产出，当前仅提供 [docs/templates/](docs/templates/) 下的待填写模板；10 项目复盘报告由周煜涵主笔，D7 交付。
