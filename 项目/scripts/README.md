# 本机一键启动 / 停止 / 备份 / 回滚 / 验证脚本（WBS 5.1）

对齐《02 项目计划》WBS 5.1「本机一键启动（MySQL 初始化脚本 + 后端 SpringBoot 进程 + 前端 Vue3 构建产物）、启动与回滚步骤」与《08 部署方案与运维手册（Runbook）》§2、§3、§4。

## 环境变量（不含明文密钥）

在 Git Bash 中部署前设置，**脚本不提供数据库口令默认值，也不保存明文凭证**：

```bash
export DB_USER=<DB_USER>
export DB_PASSWORD=<DB_PASSWORD>
# 可选：
export APP_DATA_DIR="<绝对路径>"      # 默认 项目/backend/data
export BACKEND_PORT=8081              # 默认 8081
export FRONTEND_PORT=5173             # 默认 5173
export DEPLOY_OPERATOR=陈垂琛          # 验证记录执行人
export DEVICE_CREDENTIAL=<设备凭证>    # 仅执行 V-5 时从 access_device.credential 读取注入
export DEMO_PASSWORD=<演示口令>        # 仅执行 V-3 自动化辅助时注入
```

## 脚本清单

| 脚本 | 用途 | 对应 08 条款 |
| --- | --- | --- |
| `common.sh` | 公共配置、环境变量校验、MySQL 封装、端口与进程工具 | §1.4 / §1.5 |
| `backup.sh` | `mysqldump` 全量备份 + `exports/` `reports/` 本地文件备份，输出 `BACKUP_ID` | §2 步骤 1、§4.3 |
| `start.sh` | 依赖探测 → 自动备份 → 初始化三脚本 → 构建/启动后端 → 启动前端 → 探活与代理校验 | §2 步骤 2~8 |
| `stop.sh` | 按 PID 文件与端口停止前后端进程，确认端口释放 | §4.2 步骤 1 |
| `rollback.sh` | 停服 → 恢复指定/最近备份（或 `--reinit` 重建）→ 可选回退 jar → 重启 → 验证 | §4.2 步骤 1~6 |
| `verify.sh` | 执行 V-1～V-6 并将命令输出写入 `runtime/logs/verify_<证据编号>.log` | §3 |

## 常用命令

```bash
# 首次部署（初始化演示库并启动）
bash 项目/scripts/start.sh --skip-backup

# 日常重启（保留数据库，不重新初始化）
bash 项目/scripts/start.sh --skip-backup --skip-init

# 代码更新后重新构建并启动
bash 项目/scripts/start.sh --skip-backup --skip-init --rebuild

# 单独备份
bash 项目/scripts/backup.sh

# 回滚到最近备份
bash 项目/scripts/rollback.sh

# 回滚到指定备份并回退上一稳定 jar
bash 项目/scripts/rollback.sh --backup 20261230_093000 --jar /path/to/campus-access-1.0.0.jar

# 无备份时按初始化脚本重建演示库（清空演示期间新增数据）
bash 项目/scripts/rollback.sh --reinit

# 停止服务
bash 项目/scripts/stop.sh

# 部署后验证并留档
bash 项目/scripts/verify.sh
```

## 运行态目录

`项目/scripts/runtime/` 已被 `.gitignore` 忽略，包含 `backups/`（SQL 与文件备份）、`logs/`（后端、前端与验证日志）、`pids/`（进程号）、`last_backup_id.txt`。验证通过后，请将 `verify_<证据编号>.log` 的关键输出与执行人、时间、证据编号归档到 `docs/部署验证与回滚演练记录.md`。

> 注意：V-3 四角色登录与越权、V-4 主链路浏览器操作需人工或配合 `项目/tests/postman/` 执行；脚本不会伪造未执行的验证结论。
