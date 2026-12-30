#!/usr/bin/env bash
# 部署后验证 V-1～V-6（08 部署方案与运维手册 §3）
# 用法：bash 项目/scripts/verify.sh
# 输出同时写入 runtime/logs/verify_<时间戳>.log，供 docs/部署验证与回滚演练记录.md 归档证据编号。
# 说明：V-3/V-5 需要 DEMO_PASSWORD / DEVICE_CREDENTIAL 环境变量；未设置时标记为「待人工执行」而非伪造通过。

source "$(dirname "${BASH_SOURCE[0]}")/common.sh"

EVIDENCE_ID="EVP-$(date '+%Y%m%d_%H%M%S')"
VERIFY_LOG="$LOG_DIR/verify_${EVIDENCE_ID}.log"
exec > >(tee -a "$VERIFY_LOG") 2>&1

log "开始部署验证，证据编号=$EVIDENCE_ID，执行人=${DEPLOY_OPERATOR:-陈垂琛}（可用 DEPLOY_OPERATOR 覆盖）"

check_v1() {
  echo "--- V-1 后端探活 ---"
  local out
  out="$(curl -fsS --max-time 5 "http://127.0.0.1:${BACKEND_PORT}/api/auth/captcha")"
  echo "$out" | grep -q '"code":0' && echo "$out" | grep -q 'captchaId' \
    && log "V-1 PASS" || die "V-1 FAIL：验证码接口未返回 code=0 与 captchaId"
}

check_v2() {
  echo "--- V-2 前端与代理 ---"
  curl -fsSI --max-time 5 "http://127.0.0.1:${FRONTEND_PORT}/" | grep -qi '200' || die "V-2 FAIL：首页非 200"
  curl -fsS --max-time 5 "http://127.0.0.1:${FRONTEND_PORT}/api/auth/captcha" | grep -q '"code":0' \
    || die "V-2 FAIL：/api 代理异常"
  log "V-2 PASS"
}

check_v3() {
  echo "--- V-3 演示账号与权限冒烟 ---"
  if [[ -z "${DEMO_PASSWORD:-}" ]]; then
    warn "V-3 待人工执行：未设置 DEMO_PASSWORD，按 08 §3 V-3 以 admin/security/counselor/auditor 登录后核对菜单与 403/AUTH-DENIED"
    return 0
  fi
  require_cmd python
  DEMO_PASSWORD="$DEMO_PASSWORD" python - "$BACKEND_PORT" <<'PY'
import json, os, sys, urllib.request, urllib.error
port, pwd = sys.argv[1], os.environ.get('DEMO_PASSWORD', '')
base = f'http://127.0.0.1:{port}'
def req(path, method='GET', body=None, cookie=None):
    headers = {}
    if body is not None: headers['Content-Type'] = 'application/json'
    if cookie: headers['Cookie'] = cookie
    r = urllib.request.Request(base + path, data=json.dumps(body).encode() if body else None, headers=headers, method=method)
    try:
        with urllib.request.urlopen(r, timeout=5) as resp:
            return resp.status, resp.read().decode('utf-8'), resp.headers.get('Set-Cookie')
    except urllib.error.HTTPError as e:
        return e.code, e.read().decode('utf-8'), None
for user in ['admin', 'security', 'counselor', 'auditor']:
    _, cap, _ = req('/api/auth/captcha')
    cid = json.loads(cap)['data']['captchaId']
    # 验证码需人工识别或由测试脚本注入，此处仅校验接口与角色权限矩阵由人工/Postman 完成
    print(f'captcha ready for {user}: {cid[:8]}...')
print('V-3 自动化部分：验证码接口可用；完整四角色登录与 12 例越权矩阵请执行 Postman 集合 02 组')
PY
  log "V-3 部分自动核验完成，完整结论以 Postman/人工记录为准"
}

check_v4() {
  echo "--- V-4 主链路冒烟（人工/浏览器） ---"
  cat <<'EOF'
按 08 §3 V-4 依次执行并留存截图/导出文件：
1) 查询今日通行记录 -> 2) 打开详情（抓拍图/占位图 + 前后 5 分钟临近记录）-> 3) 查看人员轨迹
-> 4) 导出当前结果并下载（核对「导出说明」页）-> 5) 异常待办处置 1 条
-> 6) 统计概览 4 项指标与图表 -> 7) 手动生成昨日汇总并下载 -> 8) 核对操作日志 QUERY/EXPORT/ANOMALY_HANDLE
EOF
  log "V-4 待人工执行并记录证据编号"
}

check_v5() {
  echo "--- V-5 设备上报冒烟 ---"
  if [[ -z "${DEVICE_CREDENTIAL:-}" ]]; then
    warn "V-5 待人工执行：未设置 DEVICE_CREDENTIAL（从 access_device.credential 获取，不落明文）"
    return 0
  fi
  local payload='{"eventId":"DEPLOY-SMOKE-001","deviceCode":"DEV001","personKey":"C100100001","passTime":"2026-12-29 09:00:00","direction":"IN","passMode":"CARD","passResult":"SUCCESS"}'
  local first second
  first="$(curl -fsS -X POST "http://127.0.0.1:${BACKEND_PORT}/api/open/events/report" \
    -H 'Content-Type: application/json' -H "X-Device-Credential: ${DEVICE_CREDENTIAL}" -d "$payload")"
  second="$(curl -fsS -X POST "http://127.0.0.1:${BACKEND_PORT}/api/open/events/report" \
    -H 'Content-Type: application/json' -H "X-Device-Credential: ${DEVICE_CREDENTIAL}" -d "$payload")"
  echo "首次：$first"
  echo "重复：$second"
  echo "$second" | grep -q '"duplicate":true' && log "V-5 PASS（幂等命中）" || warn "V-5 需核对响应中的 duplicate 字段"
}

check_v6() {
  echo "--- V-6 配置与密钥红线检查 ---"
  if grep -nE '^[[:space:]]*password:[[:space:]]*[^$[:space:]]' "$REPO_DIR/项目/backend/src/main/resources/application.yml"; then
    die "V-6 FAIL：application.yml 存在非环境变量引用的明文口令"
  fi
  log "application.yml 的 DB_PASSWORD 为环境变量引用"
  require_env
  local plain
  plain="$(mysql_cmd "$MYSQL_DB" -N -e "SELECT COUNT(*) FROM sys_user WHERE password NOT LIKE '\$2a\$10\$%';")"
  [[ "$plain" == "0" ]] || die "V-6 FAIL：sys_user 存在 $plain 条非 BCrypt 口令"
  log "sys_user 口令全部为 BCrypt 哈希"
  local hits
  hits="$(grep -rInE 'BEGIN (RSA|OPENSSH) PRIVATE KEY|AKIA[0-9A-Z]{16}|sk-[A-Za-z0-9]{20,}' \
    "$REPO_DIR" --exclude-dir=.git --exclude='*.sql' --exclude='*.csv' --exclude='*.json' --exclude='*.xml' || true)"
  [[ -z "$hits" ]] || { echo "$hits"; die "V-6 FAIL：发现疑似真实密钥"; }
  log "V-6 PASS（未发现真实密钥；模拟数据均为脚本生成）"
}

check_v1
check_v2
check_v3
check_v4
check_v5
check_v6
log "验证结束，证据日志：$VERIFY_LOG；请将执行人/时间/结论/证据编号归档到 docs/部署验证与回滚演练记录.md"
