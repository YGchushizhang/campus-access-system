#!/usr/bin/env bash
# 数据库与本地文件目录备份（08 §2 步骤 1 / §4.3 数据恢复方案）
# 用法：bash 项目/scripts/backup.sh
source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

require_env
require_cmd mysql
require_cmd mysqldump

BACKUP_ID="$(date '+%Y%m%d_%H%M%S')"
SQL_FILE="$BACKUP_DIR/backup_${BACKUP_ID}.sql"

log "备份数据库 $MYSQL_DB -> $SQL_FILE"
mysqldump_cmd "$MYSQL_DB" > "$SQL_FILE"
[[ -s "$SQL_FILE" ]] || die "备份文件为空：$SQL_FILE"
log "数据库备份完成，大小 $(du -h "$SQL_FILE" | cut -f1)"

if [[ -d "$APP_DATA_DIR/exports" || -d "$APP_DATA_DIR/reports" ]]; then
  FILE_BACKUP="$BACKUP_DIR/files_${BACKUP_ID}"
  mkdir -p "$FILE_BACKUP"
  for d in exports reports; do
    if [[ -d "$APP_DATA_DIR/$d" ]]; then
      cp -r "$APP_DATA_DIR/$d" "$FILE_BACKUP/"
    fi
  done
  log "本地导出/日报文件备份完成：$FILE_BACKUP"
fi

printf '%s\n' "$BACKUP_ID" > "$RUNTIME_DIR/last_backup_id.txt"
log "BACKUP_ID=$BACKUP_ID（回滚时：bash 项目/scripts/rollback.sh --backup $BACKUP_ID）"
