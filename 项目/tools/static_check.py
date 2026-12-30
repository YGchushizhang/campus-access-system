#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""项目静态检查脚本（WBS 4.2 代码走查与版本管理）。

用法：在项目根目录执行 python 项目/tools/static_check.py
检查项：
  1. 必需交付物是否存在；
  2. Git 跟踪文件中是否误含 node_modules / target / dist / .idea / .zip；
  3. application.yml 是否含明文数据库口令；
  4. 是否出现 GitHub Token、私钥等敏感凭据；
  5. OpenAPI 契约是否存在且可解析、覆盖核心路径；
  6. SQL schema 是否包含 24 张表及核心唯一约束；
  7. 前后端源码是否遗留 TODO / FIXME。
"""
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent.parent
ERRORS = []
WARNINGS = []


def error(msg):
    ERRORS.append(msg)


def warn(msg):
    WARNINGS.append(msg)


def read_text(path):
    try:
        return path.read_text(encoding="utf-8")
    except Exception:
        return ""


def git_tracked_files():
    if not (ROOT / ".git").exists():
        return []
    try:
        out = subprocess.check_output(
            ["git", "-C", str(ROOT), "ls-files", "-z"]
        )
        return [p for p in out.decode("utf-8", errors="ignore").split("\0") if p]
    except Exception as e:
        warn("无法读取 git ls-files：%s" % e)
        return []


def check_required_files():
    required = [
        "README.md",
        "docs/openapi.yaml",
        "docs/接口文档.md",
        "docs/开发规范.md",
        "docs/代码走查记录.md",
        "docs/G2-G3评审记录.md",
        ".editorconfig",
        ".github/pull_request_template.md",
        "项目/backend/pom.xml",
        "项目/sql/schema.sql",
        "项目/sql/base_data.sql",
        "项目/sql/mock_data.sql",
    ]
    for rel in required:
        if not (ROOT / rel).exists():
            error("缺少必需文件：%s" % rel)


def check_tracked_artifacts():
    forbidden_prefixes = (
        "项目/frontend/node_modules/",
        "项目/backend/target/",
        "项目/frontend/dist/",
        ".idea/",
        ".vscode/",
    )
    for f in git_tracked_files():
        norm = f.replace("\\", "/")
        if norm.startswith(forbidden_prefixes) or norm.endswith(".zip"):
            error("构建/临时产物不应纳入 Git：%s" % norm)


def check_datasource_password():
    yml = ROOT / "项目/backend/src/main/resources/application.yml"
    text = read_text(yml)
    if not text:
        error("无法读取 application.yml")
        return
    m = re.search(r"(?m)^\s*password:\s*(.+?)\s*$", text)
    if not m:
        error("application.yml 缺少 datasource password 配置")
        return
    value = m.group(1).strip()
    if "${DB_PASSWORD" not in value:
        error("application.yml 的数据库口令必须通过 ${DB_PASSWORD} 环境变量注入，当前为：%s" % value)
    if re.search(r"(?i)password:\s*(1234|123456|root|admin|passw(or)?d)[\"']?$", text, re.M):
        error("application.yml 存在明文弱口令")


def check_secrets():
    token_prefix = "gh" + "p_"
    pat_token = re.compile(token_prefix + r"[A-Za-z0-9]{30,}")
    pat_github_pat = re.compile("github" + r"_pat_[A-Za-z0-9_]{20,}")
    pat_private_key = re.compile(r"-----BEGIN [A-Z ]*PRIVATE KEY-----")
    pat_aws = re.compile(r"AKIA[0-9A-Z]{16}")
    scan_exts = {".java", ".js", ".vue", ".yml", ".yaml", ".xml", ".sql", ".py", ".md", ".json", ".properties"}
    files = git_tracked_files()
    if not files:
        files = [
            str(p.relative_to(ROOT))
            for p in ROOT.rglob("*")
            if p.is_file()
            and not any(part in ("node_modules", "target", "dist", ".git") for part in p.parts)
        ]
    for rel in files:
        p = ROOT / rel
        if not p.is_file() or p.suffix.lower() not in scan_exts:
            continue
        if p.resolve() == Path(__file__).resolve():
            continue
        text = read_text(p)
        if not text:
            continue
        for name, pat in (
            ("GitHub Token", pat_token),
            ("GitHub fine-grained Token", pat_github_pat),
            ("私钥", pat_private_key),
            ("AWS AccessKey", pat_aws),
        ):
            if pat.search(text):
                error("疑似敏感凭据（%s）：%s" % (name, rel))


def check_openapi():
    path = ROOT / "docs/openapi.yaml"
    text = read_text(path)
    if not text:
        error("docs/openapi.yaml 为空或不可读")
        return
    if "openapi:" not in text or "paths:" not in text:
        error("docs/openapi.yaml 缺少 openapi/paths 字段")
    for core in (
        "/api/auth/login",
        "/api/open/events/report",
        "/api/records:",
        "/api/records/trace:",
        "/api/exports/records:",
        "/api/anomalies:",
        "/api/stats/overview:",
        "/api/users:",
    ):
        if core not in text:
            error("OpenAPI 缺少核心路径：%s" % core)
    try:
        import yaml  # type: ignore

        data = yaml.safe_load(text)
        paths = data.get("paths", {}) if isinstance(data, dict) else {}
        if len(paths) < 50:
            error("OpenAPI paths 数量异常（%d），疑似接口清单不完整" % len(paths))
        for p in paths:
            if not str(p).startswith("/api/"):
                error("OpenAPI 路径应以 /api/ 开头：%s" % p)
    except ImportError:
        warn("未安装 PyYAML，仅做文本级检查")
    except Exception as e:
        error("OpenAPI YAML 解析失败：%s" % e)


def check_schema():
    path = ROOT / "项目/sql/schema.sql"
    text = read_text(path)
    if not text:
        error("无法读取 schema.sql")
        return
    catalog = re.findall(r"(?i)CREATE TABLE\s+([a-zA-Z0-9_]+)", text)
    if len(catalog) != 25:
        error("schema.sql 表数量应为 25，当前为 %d" % len(catalog))
    for key in ("uk_event_id", "uk_record_rule", "uk_anomaly_no", "uk_batch_id", "uk_report_date"):
        if key not in text:
            error("schema.sql 缺少唯一约束/唯一键：%s" % key)
    # 归档表与按月归档事件（WBS 3.1/3.3，对齐 NFR-01）
    for key in ("pass_record_archive", "idx_archive_campus_time", "evt_archive_pass_record"):
        if key not in text:
            error("schema.sql 缺少按月归档表/索引/事件：%s" % key)


def check_todo():
    roots = [ROOT / "项目/backend/src", ROOT / "项目/frontend/src"]
    for root in roots:
        if not root.exists():
            continue
        for p in root.rglob("*"):
            if p.is_file() and p.suffix.lower() in {".java", ".js", ".vue", ".xml", ".yml"}:
                text = read_text(p)
                for m in re.finditer(r"(?m)^\s*(//|#|<!--)?\s*(TODO|FIXME)\b.*$", text):
                    error("源码遗留 TODO/FIXME：%s -> %s" % (p.relative_to(ROOT), m.group(0).strip()[:80]))


def main():
    check_required_files()
    check_tracked_artifacts()
    check_datasource_password()
    check_secrets()
    check_openapi()
    check_schema()
    check_todo()
    print("== static_check 结果 ==")
    for w in WARNINGS:
        print("[WARN] " + w)
    if ERRORS:
        for e in ERRORS:
            print("[FAIL] " + e)
        print("静态检查未通过：%d 项失败" % len(ERRORS))
        return 1
    print("[OK] 静态检查通过（必需文件、Git 产物、密钥、OpenAPI、SQL、TODO 均正常）")
    return 0


if __name__ == "__main__":
    sys.exit(main())
