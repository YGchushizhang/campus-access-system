#!/usr/bin/env bash
# 公共配置与函数（08 部署方案与运维手册 Runbook §1.4 / §2）
# 所有敏感配置通过环境变量注入，脚本不包含任何明文口令或设备凭证。

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"
REPO_DIR="$(cd "$PROJECT_DIR/.." && pwd)"
RUNTIME_DIR="$SCRIPT_DIR/runtime"
BACKUP_DIR="$RUNTIME_DIR/backups"
LOG_DIR="$RUNTIME_DIR/logs"
PID_DIR="$RUNTIME_DIR/pids"

BACKEND_PORT="${BACKEND_PORT:-8081}"
FRONTEND_PORT="${FRONTEND_PORT:-5173}"
BACKEND_JAR="${BACKEND_JAR:-$PROJECT_DIR/backend/target/campus-access-1.0.0.jar}"
APP_DATA_DIR="${APP_DATA_DIR:-$PROJECT_DIR/backend/data}"
MYSQL_HOST="${MYSQL_HOST:-127.0.0.1}"
MYSQL_DB="${MYSQL_DB:-campus_access}"

mkdir -p "$RUNTIME_DIR" "$BACKUP_DIR" "$LOG_DIR" "$PID_DIR"

log()  { printf '[%s] [INFO] %s\n' "$(date '+%Y-%m-%d %H:%M:%S')" "$*"; }
warn() { printf '[%s] [WARN] %s\n' "$(date '+%Y-%m-%d %H:%M:%S')" "$*" >&2; }
die()  { printf '[%s] [ERROR] %s\n' "$(date '+%Y-%m-%d %H:%M:%S')" "$*" >&2; exit 1; }

require_env() {
  [[ -n "${DB_USER:-}" ]] || die "未设置 DB_USER 环境变量（示例：export DB_USER=<DB_USER>）"
  [[ -n "${DB_PASSWORD:-}" ]] || die "未设置 DB_PASSWORD 环境变量（示例：export DB_PASSWORD=<DB_PASSWORD>）；禁止在脚本中写明文口令"
}

require_cmd() {
  command -v "$1" >/dev/null 2>&1 || die "缺少命令：$1，请先按 08 文档 §1.1 安装并加入 PATH"
}

mysql_cmd() {
  # 使用 MYSQL_PWD 传参避免命令行暴露口令；退出码与输出原样返回
  MYSQL_PWD="$DB_PASSWORD" mysql -h "$MYSQL_HOST" -u "$DB_USER" --default-character-set=utf8mb4 "$@"
}

mysqldump_cmd() {
  MYSQL_PWD="$DB_PASSWORD" mysqldump -h "$MYSQL_HOST" -u "$DB_USER" --default-character-set=utf8mb4 "$@"
}

wait_for_url() {
  local url="$1" label="$2" timeout="${3:-90}"
  local i=0
  while (( i < timeout )); do
    if curl -fsS --max-time 2 "$url" >/dev/null 2>&1; then
      log "$label 就绪：$url"
      return 0
    fi
    sleep 1
    ((i++))
  done
  die "$label 在 ${timeout}s 内未就绪：$url，请查看 $LOG_DIR"
}

port_pid() {
  local port="$1"
  # Windows Git Bash 优先 netstat，其他系统回退 lsof
  if command -v netstat >/dev/null 2>&1; then
    netstat -ano | awk -v p=":$port" '$0 ~ p && $0 ~ /LISTENING/ {print $NF; exit}'
  elif command -v lsof >/dev/null 2>&1; then
    lsof -tiTCP:"$port" -sTCP:LISTEN | head -1
  fi
}

kill_pid() {
  local pid="$1" label="$2"
  [[ -n "$pid" ]] || return 0
  if kill -0 "$pid" 2>/dev/null; then
    log "停止 $label (PID=$pid)"
    kill "$pid" 2>/dev/null || true
    sleep 2
    if kill -0 "$pid" 2>/dev/null; then
      warn "$label 未响应，强制结束"
      if command -v taskkill >/dev/null 2>&1; then
        taskkill //F //PID "$pid" >/dev/null 2>&1 || true
      else
        kill -9 "$pid" 2>/dev/null || true
      fi
    fi
  fi
}

latest_backup() {
  ls -1t "$BACKUP_DIR"/backup_*.sql 2>/dev/null | head -1 || true
}
