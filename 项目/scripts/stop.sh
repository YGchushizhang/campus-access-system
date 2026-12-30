#!/usr/bin/env bash
# 一键停止前端与后端进程（08 §4.2 回滚步骤 1）
# 用法：bash 项目/scripts/stop.sh
source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

stop_one() {
  local name="$1" pid_file="$2" port="$3"
  local pid=""
  if [[ -f "$pid_file" ]]; then pid="$(cat "$pid_file")"; fi
  if [[ -z "$pid" ]] || ! kill -0 "$pid" 2>/dev/null; then
    pid="$(port_pid "$port")"
  fi
  kill_pid "$pid" "$name"
  rm -f "$pid_file"
  if [[ -n "$(port_pid "$port")" ]]; then
    die "$name 端口 $port 仍被监听：PID=$(port_pid "$port")"
  fi
  log "$name 已停止，端口 $port 空闲"
}

stop_one "后端" "$PID_DIR/backend.pid" "$BACKEND_PORT"
stop_one "前端" "$PID_DIR/frontend.pid" "$FRONTEND_PORT"
log "停止完成"
