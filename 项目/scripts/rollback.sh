#!/usr/bin/env bash
# 一键回滚：停服 -> 恢复数据库备份（或重新初始化）-> 可选回退 jar -> 启动 -> 验证
# 用法：
#   bash 项目/scripts/rollback.sh                       # 使用最近一次备份
#   bash 项目/scripts/rollback.sh --backup 20261230_093000
#   bash 项目/scripts/rollback.sh --reinit               # 无备份时用 schema+base_data+mock_data 重建演示库
#   bash 项目/scripts/rollback.sh --jar /path/to/old.jar # 同时回退后端制品
# 对齐 08 §4.2 回滚步骤 1~6；演示期间新增数据恢复前须评估可丢弃性。

source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

BACKUP_ID=""
REINIT=0
ROLLBACK_JAR=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    --backup) BACKUP_ID="${2:-}"; shift 2 ;;
    --reinit) REINIT=1; shift ;;
    --jar) ROLLBACK_JAR="${2:-}"; shift 2 ;;
    *) die "未知参数：$1" ;;
  esac
done

require_env
require_cmd mysql
require_cmd curl

# 1. 停止服务
bash "$SCRIPT_DIR/stop.sh"

# 2. 回退应用制品（可选）
if [[ -n "$ROLLBACK_JAR" ]]; then
  [[ -f "$ROLLBACK_JAR" ]] || die "指定的回退制品不存在：$ROLLBACK_JAR"
  cp "$ROLLBACK_JAR" "$BACKEND_JAR"
  log "已回退后端制品：$BACKEND_JAR"
fi

# 3. 恢复数据库
if (( REINIT == 1 )); then
  log "按初始化 SQL 重建演示库（会清空演示期间新增数据）"
  mysql_cmd < "$PROJECT_DIR/sql/schema.sql"
  mysql_cmd "$MYSQL_DB" < "$PROJECT_DIR/sql/base_data.sql"
  mysql_cmd "$MYSQL_DB" < "$PROJECT_DIR/sql/mock_data.sql"
else
  if [[ -z "$BACKUP_ID" ]]; then
    SQL_FILE="$(latest_backup)"
    [[ -n "$SQL_FILE" ]] || die "未找到备份文件；请指定 --backup <BACKUP_ID> 或使用 --reinit"
    BACKUP_ID="$(basename "$SQL_FILE" | sed 's/^backup_//; s/\.sql$//')"
  else
    SQL_FILE="$BACKUP_DIR/backup_${BACKUP_ID}.sql"
  fi
  [[ -f "$SQL_FILE" && -s "$SQL_FILE" ]] || die "备份文件不存在或为空：$SQL_FILE"
  log "恢复数据库：$SQL_FILE"
  mysql_cmd "$MYSQL_DB" < "$SQL_FILE"
  FILE_BACKUP="$BACKUP_DIR/files_${BACKUP_ID}"
  if [[ -d "$FILE_BACKUP" ]]; then
    for d in exports reports; do
      if [[ -d "$FILE_BACKUP/$d" ]]; then
        mkdir -p "$APP_DATA_DIR/$d"
        cp -r "$FILE_BACKUP/$d/." "$APP_DATA_DIR/$d/"
      fi
    done
    log "已恢复导出/日报文件目录：$FILE_BACKUP"
  fi
fi

log "回滚核对：表数量=$(mysql_cmd "$MYSQL_DB" -N -e "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='$MYSQL_DB';")，通行记录=$(mysql_cmd "$MYSQL_DB" -N -e "SELECT COUNT(*) FROM pass_record;")"

# 4. 重启并验证（V-1～V-6）
bash "$SCRIPT_DIR/start.sh" --skip-backup --skip-init
bash "$SCRIPT_DIR/verify.sh" || warn "回滚后验证未全部通过，请按 08 §4.2 步骤 5~6 排查并通报项目负责人"

log "回滚完成，原因与证据编号请登记到 docs/部署验证与回滚演练记录.md 与 09 遗留问题"
