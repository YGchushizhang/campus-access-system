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
│   └── G2-G3评审记录.md             # G2 需求确认与 G3 设计评审记录
├── 项目/
│   ├── backend/                     # SpringBoot 3.3.5 + MyBatis-Plus 后端
│   ├── frontend/                    # Vue3 + Vite + Element Plus 前端
│   ├── sql/                         # schema.sql / base_data.sql / mock_data.sql
│   └── tools/                       # gen_mock_data.py / static_check.py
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

## 配置说明

- 数据库账号与口令：通过环境变量 `DB_USER`、`DB_PASSWORD` 注入，`application.yml` 不提供明文默认口令。
- 已有库升级：执行 `项目/sql/migration_20261229.sql` 新增归档表、对账待处理表与 `archive_retention_months` 参数；全量重建则按上面的 `schema.sql → base_data.sql → mock_data.sql` 执行。
- 数据目录：`APP_DATA_DIR`（默认 `./data`），导出文件位于 `exports/`，日报位于 `reports/`。
- 业务参数：在 `sys_param` 表与「数据字典与参数」页面维护（查询默认/最大跨度、导出同步门槛、日志保留、日报开关等）。
- 归档与保留：通行记录在线保留最近 `archive_retention_months`（默认 12）个月，每月 1 日 01:30 自动归档到 `pass_record_archive`，在线查询可回溯 12 个月；操作/登录日志每日 02:00 归档超过 `log_retain_days`（默认 180，且不得低于 180）天的记录到对应归档表。可手动调用 `/api/ingest/archive/run`、`/api/logs/archive/run` 补跑。
- 性能与一致性：通行记录列表用延迟关联分页、导出用游标分批；对账缺失时段写入 `reconcile_pending` 并可通知/处理；导入预校验结果 30 分钟过期；字典引用保护与人员证号有效期内唯一校验已生效。设计补充见 `docs/04-05设计补充_归档_索引_分页.md`。
- 模拟数据重新生成：`python tools/gen_mock_data.py --out 项目/sql/mock_data.sql`（在项目根目录执行，生成 240 人、约 5491 条通行记录、70 条异常、50 条待认领）。

## 接口契约与开发规范

- 接口冻结契约：[docs/openapi.yaml](docs/openapi.yaml)（2026-12-29 冻结，OpenAPI 3.0.3）
- 接口说明：[docs/接口文档.md](docs/接口文档.md)
- 开发与提交规范：[docs/开发规范.md](docs/开发规范.md)
- 代码走查记录：[docs/代码走查记录.md](docs/代码走查记录.md)
- G2/G3 评审记录：[docs/G2-G3评审记录.md](docs/G2-G3评审记录.md)

提交前执行静态检查：

```bash
python 项目/tools/static_check.py
```

## 流程文档

- [01 项目立项报告](<./01_项目立项报告.docx>)
- [02 项目计划](<./02_项目计划.docx>)
- [03 需求规格说明书（SRS）](<./03_需求规格说明书SRS.docx>)
- [04 系统设计文档](<./04_系统设计文档.docx>)
- [05 架构决策记录（ADR）](<./05_架构决策记录ADR.docx>)
- [06 测试计划](<./06_测试计划.docx>)
- [08 部署方案与运维手册（Runbook）](<./08_部署方案与运维手册Runbook.docx>)
- [团队分工与职责说明](<./团队分工与职责说明.docx>)

> 07 测试报告、09 交付验收报告、10 项目复盘报告按项目计划在 D6/D7 阶段产出，当前未包含在仓库中。
