# -*- coding: utf-8 -*-
"""
06 测试计划配套测试数据样本生成脚本（WBS 3.2 / WBS 4.1，D4 交付）

用法（在项目根目录执行）：
  python 项目/tools/gen_test_data.py
  python 项目/tools/gen_test_data.py --out-dir 项目/testdata

产出（全部为模拟数据，不含真实师生个人信息）：
  - import_records_10000.csv   1 万条通行记录导入样本（含 10 行故意错误，预期 9990 成功 / 10 失败）
  - report_events_10000.csv    1 万条设备上报样本（9900 个唯一事件号 + 100 条重复事件号，供 JMeter/批量上报）
  - report_events_10000.json   同上 JSON 数组，供 /api/open/events/batch 或接口调试
  - repeat_eventid_100.csv     100 条重复事件号专项样本（100 个事件号 × 2 次 = 200 行）
  - unmatched_50.csv           50 条未匹配/待认领样本（AC-07：10 条认领、5 条作废）
  - persons_1000.csv           1000 条人员导入样本（含 3 行错误，预期 997 成功 / 3 失败，AC-04）

生成的列顺序与 ImportService.precheckRecords / precheckPersons 一致，可直接上传。
"""
import argparse
import csv
import datetime
import json
import os
import random

random.seed(20261230)

RECORD_HEADER = ['事件唯一号', '设备编号', '人员标识', '通行时间', '方向', '通行方式', '通行结果', '失败原因', '抓拍地址']
PERSON_HEADER = ['姓名', '人员类别', '学号', '工号', '证件号', '手机号', '门禁卡号', '院系编码', '有效期起', '有效期止']
DEVICES = ['DEV%03d' % i for i in range(1, 12)]
DEPTS = ['CS', 'EE', 'ME', 'EM', 'FL', 'PE']
MODES = ['CARD', 'FACE', 'QRCODE', 'IDCARD']
FAIL_REASONS = ['NO_PERMISSION', 'EXPIRED', 'VERIFY_FAILED', 'OTHER']
SURNAMES = list('王李张刘陈杨黄赵周吴徐孙马朱胡郭何高林罗郑梁谢宋唐许韩冯邓曹彭曾')
GIVEN = list('伟芳娜敏静丽强磊军洋勇艳杰涛明超秀霞平刚桂英华玉兰文辉建华志强晓东雨欣子涵思远嘉怡梓轩诗琪博宇佳宁')

# 导入样本中的 10 行故意错误：行号（不含表头，从 1 计）→ 错误类型
IMPORT_ERROR_ROWS = {
    100: 'missing_event_id',
    500: 'unknown_device',
    1000: 'bad_time',
    2000: 'bad_direction',
    3000: 'bad_mode',
    4000: 'bad_fail_reason',
    5000: 'duplicate_in_file',
    6000: 'long_snapshot',
    7000: 'long_event_id',
    9000: 'disabled_device',
}
# 人员导入样本中的 3 行故意错误
PERSON_ERROR_ROWS = {
    120: 'missing_name',
    340: 'bad_person_type',
    780: 'duplicate_card_no',
}


def write_csv(path, header, rows):
    with open(path, 'w', encoding='utf-8-sig', newline='') as f:
        w = csv.writer(f)
        w.writerow(header)
        w.writerows(rows)


def fmt_time(t):
    return t.strftime('%Y-%m-%d %H:%M:%S')


def rand_name():
    return random.choice(SURNAMES) + random.choice(GIVEN) + (random.choice(GIVEN) if random.random() < 0.6 else '')


def base_record(row_no, now, prefix='IMP'):
    day_off = random.randint(0, 13)
    pass_time = (now - datetime.timedelta(days=day_off, minutes=random.randint(0, 600))).replace(second=random.randint(0, 59))
    person_idx = random.randint(1, 240)
    return [
        '%s-%s-%06d' % (prefix, now.strftime('%Y%m%d'), row_no),
        random.choice(DEVICES),
        'C1001%05d' % person_idx,
        fmt_time(pass_time),
        random.choice(['IN', 'OUT']),
        random.choice(MODES),
        'SUCCESS',
        '',
        '/snapshots/snap%d.svg' % random.randint(1, 5),
    ]


def gen_import_records(out_dir, now):
    rows = []
    for i in range(1, 10001):
        r = base_record(i, now)
        err = IMPORT_ERROR_ROWS.get(i)
        if err == 'missing_event_id':
            r[0] = ''
        elif err == 'unknown_device':
            r[1] = 'DEV999'
        elif err == 'bad_time':
            r[3] = '2026/12/30 09:00:00'
        elif err == 'bad_direction':
            r[4] = 'UNKNOWN'
        elif err == 'bad_mode':
            r[5] = 'FACE_ID'
        elif err == 'bad_fail_reason':
            r[6] = 'FAIL'
            r[7] = 'UNKNOWN_REASON'
        elif err == 'duplicate_in_file':
            r[0] = rows[49][0]  # 与第 50 行重复
        elif err == 'long_snapshot':
            r[8] = '/snapshots/' + 'x' * 260 + '.svg'
        elif err == 'long_event_id':
            r[0] = 'E' * 70
        elif err == 'disabled_device':
            r[1] = 'DEV012'  # 演示数据中 12 号设备停用
        rows.append(r)
    write_csv(os.path.join(out_dir, 'import_records_10000.csv'), RECORD_HEADER, rows)
    return rows


def gen_report_events(out_dir, now):
    """10000 条上报样本：9900 条新事件 + 100 条与前面重复的 eventId。"""
    events = []
    for i in range(1, 9901):
        t = now - datetime.timedelta(minutes=random.randint(1, 60 * 24 * 7))
        events.append({
            'eventId': 'RPT-%s-%06d' % (now.strftime('%Y%m%d'), i),
            'deviceCode': random.choice(DEVICES),
            'personKey': 'C1001%05d' % random.randint(1, 240),
            'passTime': fmt_time(t),
            'direction': random.choice(['IN', 'OUT']),
            'passMode': random.choice(MODES),
            'passResult': 'SUCCESS' if random.random() > 0.04 else 'FAIL',
            'failReason': random.choice(FAIL_REASONS) if random.random() < 0.04 else None,
            'snapshotUrl': '/snapshots/snap%d.svg' % random.randint(1, 5),
        })
    dup_events = []
    # 100 条重复事件号，取自前 9900 条中的不同事件
    for i in range(1, 101):
        src = dict(events[i * 10 - 1])
        dup_events.append(src)
        events.append(src)
    assert len(events) == 10000
    assert len({e['eventId'] for e in events}) == 9900

    csv_rows = [[e['eventId'], e['deviceCode'], e['personKey'], e['passTime'], e['direction'],
                 e['passMode'], e['passResult'], e['failReason'] or '', e['snapshotUrl'] or ''] for e in events]
    write_csv(os.path.join(out_dir, 'report_events_10000.csv'), RECORD_HEADER, csv_rows)
    with open(os.path.join(out_dir, 'report_events_10000.json'), 'w', encoding='utf-8') as f:
        json.dump(events, f, ensure_ascii=False, indent=2)

    dup_rows = []
    for e in dup_events:
        for _ in range(2):
            dup_rows.append([e['eventId'], e['deviceCode'], e['personKey'], e['passTime'], e['direction'],
                             e['passMode'], e['passResult'], e['failReason'] or '', e['snapshotUrl'] or ''])
    write_csv(os.path.join(out_dir, 'repeat_eventid_100.csv'), RECORD_HEADER, dup_rows)
    return dup_events


def gen_unmatched(out_dir, now):
    rows = []
    for i in range(1, 51):
        t = now - datetime.timedelta(days=random.randint(0, 6), minutes=random.randint(5, 600))
        rows.append([
            'UNM-%s-%04d' % (now.strftime('%Y%m%d'), i),
            random.choice(DEVICES),
            'UNKNOWN-%04d' % (9000 + i),
            fmt_time(min(t, now)),
            random.choice(['IN', 'OUT']),
            random.choice(['CARD', 'QRCODE']),
            'SUCCESS',
            '',
            '/snapshots/snap%d.svg' % random.randint(1, 5),
        ])
    write_csv(os.path.join(out_dir, 'unmatched_50.csv'), RECORD_HEADER, rows)
    return rows


def gen_persons(out_dir, now):
    rows = []
    for i in range(1, 1001):
        ptype = 'STUDENT' if i <= 850 else ('STAFF' if i <= 970 else 'VISITOR')
        dept = DEPTS[(i - 1) % 6] if ptype != 'VISITOR' else ''
        row = [
            rand_name(), ptype,
            '2024%02d%04d' % ((i - 1) % 6 + 1, i) if ptype == 'STUDENT' else '',
            'T%05d' % i if ptype == 'STAFF' else '',
            '3201022005%08d' % (10000000 + i),
            '13%09d' % (100000000 + i),
            'C1T%08d' % (400000 + i),
            dept, '2024-09-01', '2028-08-31',
        ]
        err = PERSON_ERROR_ROWS.get(i)
        if err == 'missing_name':
            row[0] = ''
        elif err == 'bad_person_type':
            row[1] = 'UNKNOWN'
        elif err == 'duplicate_card_no':
            row[6] = rows[9][6]  # 与第 10 行卡号重复
        rows.append(row)
    write_csv(os.path.join(out_dir, 'persons_1000.csv'), PERSON_HEADER, rows)
    return rows


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--out-dir', default='项目/testdata')
    args = ap.parse_args()
    os.makedirs(args.out_dir, exist_ok=True)
    now = datetime.datetime.now().replace(microsecond=0)
    gen_import_records(args.out_dir, now)
    gen_report_events(args.out_dir, now)
    gen_unmatched(args.out_dir, now)
    gen_persons(args.out_dir, now)
    print('generated test data in %s: import=10000(9990 valid/10 invalid), report=10000(9900 unique + 100 dup), '
          'repeat_eventid=100 pairs, unmatched=50, persons=1000(997 valid/3 invalid)' % args.out_dir)
    print('import error rows (1-based, no header):', sorted(IMPORT_ERROR_ROWS.items()))
    print('person error rows (1-based, no header):', sorted(PERSON_ERROR_ROWS.items()))


if __name__ == '__main__':
    main()
