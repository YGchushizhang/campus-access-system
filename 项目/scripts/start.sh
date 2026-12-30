#!/usr/bin/env bash
# 本机一键启动：MySQL 初始化（schema + base_data + mock_data）+ 后端 SpringBoot + 前端 Vue3
# 用法：bash 项目/scripts/start.sh [--skip-backup] [--skip-init] [--rebuild]
# 对齐 02 WBS 5.1 与 08 部署方案 §2 步骤 2~8；敏感配置仅来自环境变量 DB_USER / DB_PASSWORD。

source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

SKIP_BACKUP=0
SKIP_INIT=0
REBUILD=0
for arg in "$@"; do
  case "$arg" in
    --skip-backup) SKIP_BACKUP=1 ;;
    --skip-init)   SKIP_INIT=1 ;;
    --rebuild)     REBUILD=1 ;;
    *) die "未知参数：$arg" ;;
  esac
done

require_env
for c in java mvn node npm mysql curl; do require_cmd "$c"; done

java -version 2>&1 | head -1
node -v
mysql --version

# 1. 备份现有库（首次部署可 --skip-backup 跳过）
if (( SKIP_BACKUP == 0 )); then
  if mysql_cmd -e "USE $MYSQL_DB;" >/dev/null 2>&1; then
    bash "$SCRIPT_DIR/backup.sh"
  else
    log "数据库 $MYSQL_DB 不存在，按首次部署跳过备份"
  fi
fi

# 2. 初始化数据库
if (( SKIP_INIT == 0 )); then
  log "初始化 $MYSQL_DB（schema.sql -> base_data.sql -> mock_data.sql）"
  mysql_cmd < "$PROJECT_DIR/sql/schema.sql"
  mysql_cmd "$MYSQL_DB" < "$PROJECT_DIR/sql/base_data.sql"
  mysql_cmd "$MYSQL_DB" < "$PROJECT_DIR/sql/mock_data.sql"
  log "数据库初始化完成：$(mysql_cmd "$MYSQL_DB" -N -e "SELECT COUNT(*) FROM pass_record;") 条通行记录"
fi

# 3. 构建后端
if (( REBUILD == 1 )) || [[ ! -f "$BACKEND_JAR" ]]; then
  log "构建后端 jar"
  (cd "$PROJECT_DIR/backend" && mvn -q -DskipTests package)
fi
[[ -f "$BACKEND_JAR" ]] || die "未找到后端制品：$BACKEND_JAR"

# 4. 启动后端
BACKEND_PID_FILE="$PID_DIR/backend.pid"
if [[ -f "$BACKEND_PID_FILE" ]] && kill -0 "$(cat "$BACKEND_PID_FILE")" 2>/dev/null; then
  log "后端已在运行（PID=$(cat "$BACKEND_PID_FILE")），跳过重复启动"
else
  log "启动后端（端口 $BACKEND_PORT，日志 $LOG_DIR/backend.log）"
  (cd "$PROJECT_DIR/backend" && \
    DB_USER="$DB_USER" DB_PASSWORD="$DB_PASSWORD" APP_DATA_DIR="$APP_DATA_DIR" \
    nohup java -jar "$BACKEND_JAR" > "$LOG_DIR/backend.log" 2>&1 & echo $! > "$BACKEND_PID_FILE")
fi
wait_for_url "http://127.0.0.1:${BACKEND_PORT}/api/auth/captcha" "后端" 90

# 5. 启动前端（优先构建产物 preview，未构建则 dev）
FRONTEND_PID_FILE="$PID_DIR/frontend.pid"
if [[ -f "$FRONTEND_PID_FILE" ]] && kill -0 "$(cat "$FRONTEND_PID_FILE")" 2>/dev/null; then
  log "前端已在运行（PID=$(cat "$FRONTEND_PID_FILE")），跳过重复启动"
else
  if [[ -d "$PROJECT_DIR/frontend/dist" ]]; then
    log "启动前端静态构建产物 preview（端口 $FRONTEND_PORT）"
    (cd "$PROJECT_DIR/frontend" && nohup npm run preview -- --host 127.0.0.1 --port "$FRONTEND_PORT" \
      > "$LOG_DIR/frontend.log" 2>&1 & echo $! > "$FRONTEND_PID_FILE")
  else
    log "前端 dist 不存在，安装依赖并启动 dev（端口 $FRONTEND_PORT）"
    (cd "$PROJECT_DIR/frontend" && npm install --no-audit --no-fund && \
      nohup npm run dev -- --host 127.0.0.1 --port "$FRONTEND_PORT" \
      > "$LOG_DIR/frontend.log" 2>&1 & echo $! > "$FRONTEND_PID_FILE")
  fi
fi
wait_for_url "http://127.0.0.1:${FRONTEND_PORT}/" "前端" 90

# 6. 代理探测（08 §2 步骤 8）
curl -fsS "http://127.0.0.1:${FRONTEND_PORT}/api/auth/captcha" | grep -q '"code":0' \
  || die "前端 /api 代理异常，请核对 vite.config.js 代理目标端口"
curl -fsSI "http://127.0.0.1:${FRONTEND_PORT}/snapshots/snap1.svg" | grep -qi '200' \
  || die "前端 /snapshots 代理异常"

log "启动完成：前端 http://127.0.0.1:${FRONTEND_PORT}  后端 http://127.0.0.1:${BACKEND_PORT}"
log "下一步：bash 项目/scripts/verify.sh（执行 08 §3 V-1～V-6 并留档）"
