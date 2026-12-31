# -*- coding: utf-8 -*-
"""
06 测试计划 §4 准入附加项 / WBS 3.2 测试数据齐套性校验脚本。

用法：python 项目/tools/check_testdata.py [--out-dir 项目/testdata]
校验：1 万条导入样本、1 万条上报样本（含 100 条重复事件号）、
      100 条重复事件号专项样本、50 条未匹配样本、1000 条人员导入样本。
任何一项不符即以退出码 1 结束，便于纳入 G4 准入核验。
"""
import argparse
import collections
import csv
import json
import os
import re
import sys

RECORD_HEADER = ['事件唯一号', '设备编号', '人员标识', '通行时间', '方向', '通行方式', '通行结果', '失败原因', '抓拍地址']
PERSON_HEADER = ['姓名', '人员类别', '学号', '工号', '证件号', '手机号', '门禁卡号', '院系编码', '有效期起', '有效期止']

IMPORT_ERROR_ROWS = {100, 500, 1000, 2000, 3000, 4000, 5000, 6000, 7000, 9000}
PERSON_ERROR_ROWS = {120, 340, 780}
VALID_DIRECTIONS = {'IN', 'OUT'}
VALID_MODES = {'CARD', 'FACE', 'QRCODE', 'IDCARD'}
VALID_RESULTS = {'SUCCESS', 'FAIL'}
VALID_FAIL_REASONS = {'NO_PERMISSION', 'EXPIRED', 'VERIFY_FAILED', 'OTHER'}
VALID_PERSON_TYPES = {'STUDENT', 'STAFF', 'VISITOR'}
TIME_PATTERN = re.compile(r'^\d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}$')

results = []


def check(name, ok, detail):
    results.append((name, ok, detail))
    print('[%s] %-40s %s' % ('OK' if ok else 'FAIL', name, detail))


def load_csv(out_dir, filename, header):
    path = os.path.join(out_dir, filename)
    if not os.path.exists(path):
        check('文件存在 ' + filename, False, '缺失: ' + path)
        return None
    with open(path, encoding='utf-8-sig', newline='') as f:
        reader = csv.reader(f)
        rows = list(reader)
    ok_header = rows[0] == header if rows else False
    check('表头对齐 ' + filename, ok_header, ','.join(rows[0]) if rows else '空文件')
    return rows[1:] if ok_header else None


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--out-dir', default='项目/testdata')
    args = ap.parse_args()
    out_dir = args.out_dir

    # 1) 1 万条导入样本
    imp = load_csv(out_dir, 'import_records_10000.csv', RECORD_HEADER)
    if imp is not None:
        check('导入样本行数', len(imp) == 10000, '实际 %d 行（预期 10000）' % len(imp))
        seen = set()
        bad_rows = set()
        for i, r in enumerate(imp, 1):
            event_id, dev, _person, pass_time, direction, mode, result, fail_reason, snap = r
            bad = (not event_id or len(event_id) > 64 or event_id in seen or
                   dev in ('DEV999', 'DEV012') or not TIME_PATTERN.match(pass_time) or
                   direction not in VALID_DIRECTIONS or mode not in VALID_MODES or
                   result not in VALID_RESULTS or
                   (result == 'FAIL' and fail_reason not in VALID_FAIL_REASONS) or len(snap) > 255)
            if bad:
                bad_rows.add(i)
            elif event_id:
                seen.add(event_id)
        check('导入样本成功/失败行', len(imp) - len(bad_rows) == 9990 and len(bad_rows) == 10,
              '预期 9990 成功 / 10 失败，实际 %d 成功 / %d 失败' % (len(imp) - len(bad_rows), len(bad_rows)))
        check('导入样本错误行号可定位', bad_rows == IMPORT_ERROR_ROWS,
              '实际错误行号 %s' % sorted(bad_rows))

    # 2) 1 万条上报样本（CSV + JSON）含 100 条重复事件号
    rpt = load_csv(out_dir, 'report_events_10000.csv', RECORD_HEADER)
    if rpt is not None:
        ids = [r[0] for r in rpt]
        counter = collections.Counter(ids)
        dup_ids = {k for k, v in counter.items() if v > 1}
        check('上报样本行数', len(rpt) == 10000, '实际 %d 条（预期 10000）' % len(rpt))
        check('上报样本唯一事件号', len(counter) == 9900, '唯一事件号 %d 个（预期 9900）' % len(counter))
        check('上报样本重复事件号', len(dup_ids) == 100, '重复事件号 %d 个（预期 100，落库 9900 条）' % len(dup_ids))
    json_path = os.path.join(out_dir, 'report_events_10000.json')
    if os.path.exists(json_path):
        data = json.load(open(json_path, encoding='utf-8'))
        check('上报 JSON 条目数', len(data) == 10000, '实际 %d 条（预期 10000）' % len(data))
    else:
        check('上报 JSON 文件存在', False, '缺失: ' + json_path)

    # 3) 100 条重复事件号幂等专项样本
    dup = load_csv(out_dir, 'repeat_eventid_100.csv', RECORD_HEADER)
    if dup is not None:
        counter = collections.Counter(r[0] for r in dup)
        check('重复事件号专项行数', len(dup) == 200, '实际 %d 行（100 事件号 × 2 次）' % len(dup))
        check('重复事件号专项成对', len(counter) == 100 and set(counter.values()) == {2},
              '唯一事件号 %d 个，每个出现 2 次' % len(counter))

    # 4) 50 条未匹配样本
    unm = load_csv(out_dir, 'unmatched_50.csv', RECORD_HEADER)
    if unm is not None:
        keys = [r[2] for r in unm]
        expected = {'UNKNOWN-%d' % i for i in range(9001, 9051)}
        check('未匹配样本行数', len(unm) == 50, '实际 %d 行（预期 50）' % len(unm))
        check('未匹配人员标识', set(keys) == expected, 'UNKNOWN-9001~9050 全覆盖' if set(keys) == expected else '标识不符')

    # 5) 1000 条人员导入样本
    per = load_csv(out_dir, 'persons_1000.csv', PERSON_HEADER)
    if per is not None:
        seen_cards = set()
        bad_rows = set()
        for i, r in enumerate(per, 1):
            if not r[0] or r[1] not in VALID_PERSON_TYPES or r[6] in seen_cards:
                bad_rows.add(i)
            else:
                seen_cards.add(r[6])
        check('人员导入样本行数', len(per) == 1000, '实际 %d 行（预期 1000）' % len(per))
        check('人员导入成功/失败行', len(per) - len(bad_rows) == 997 and len(bad_rows) == 3,
              '预期 997 成功 / 3 失败，实际 %d 成功 / %d 失败' % (len(per) - len(bad_rows), len(bad_rows)))
        check('人员导入错误行号可定位', bad_rows == PERSON_ERROR_ROWS,
              '实际错误行号 %s' % sorted(bad_rows))

    failed = [r for r in results if not r[1]]
    print('\n齐套性校验：%d/%d 项通过' % (len(results) - len(failed), len(results)))
    return 1 if failed else 0


if __name__ == '__main__':
    sys.exit(main())
