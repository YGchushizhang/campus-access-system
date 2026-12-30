# -*- coding: utf-8 -*-
"""
模拟数据生成脚本（WBS 3.2）
用法：
  python tools/gen_mock_data.py                          # 生成演示用模拟数据 sql/mock_data.sql
  python tools/gen_mock_data.py --records 200000         # 生成更大规模通行记录（追加导入）
  python tools/gen_mock_data.py --persons 5000 --records 1000000 --out sql/large_data.sql
说明：
  - 全部为脚本生成的模拟数据，不含任何真实师生个人信息
  - 通行记录覆盖最近 14 天，包含重复事件号样本（由上报接口压测构造）、未匹配记录、作废记录与 6 类异常样本
"""
import argparse
import datetime
import random

random.seed(20261229)

SURNAMES = list("王李张刘陈杨黄赵周吴徐孙马朱胡郭何高林罗郑梁谢宋唐许韩冯邓曹彭曾")
GIVEN = list("伟芳娜敏静丽强磊军洋勇艳杰涛明超秀霞平刚桂英华玉兰文辉建华志强晓东雨欣子涵思远嘉怡梓轩诗琪博宇佳宁")

DEPTS = [(1, 'CS'), (2, 'EE'), (3, 'ME'), (4, 'EM'), (5, 'FL'), (6, 'PE')]
# (building_id, campus_id) 对应点位
POINTS = {
    1: (1, 1, 'GATE'), 2: (2, 1, 'TEACHING'), 3: (2, 1, 'TEACHING'), 4: (3, 1, 'DORM'),
    5: (4, 1, 'LAB'), 6: (4, 1, 'LAB'), 7: (5, 2, 'GATE'), 8: (6, 2, 'TEACHING'),
    9: (7, 2, 'DORM'), 10: (8, 3, 'GATE'), 11: (9, 3, 'LAB')
}
DEVICE_BY_POINT = {1: 1, 2: 2, 3: 3, 4: 4, 5: 5, 6: 6, 7: 7, 8: 8, 9: 9, 10: 10, 11: 11}
POINT_NAME = {1: '主校区南门', 2: '一教东门', 3: '一教西门', 4: '1栋公寓入口', 5: '信息楼实验室入口',
              6: '信息楼大厅', 7: '东区北门', 8: '东教A座入口', 9: '东区公寓入口', 10: '南校区正门', 11: '南实验楼入口'}
GATES = [1, 7, 10]
MODES = ['CARD', 'FACE', 'QRCODE', 'IDCARD']
FAIL_REASONS = ['NO_PERMISSION', 'EXPIRED', 'VERIFY_FAILED', 'OTHER']


def dt_str(t):
    return t.strftime('%Y-%m-%d %H:%M:%S')


def rand_name(used):
    while True:
        n = random.choice(SURNAMES) + random.choice(GIVEN) + (random.choice(GIVEN) if random.random() < 0.6 else '')
        if n not in used:
            used.add(n)
            return n


def gen_persons(count):
    used = set()
    persons = []
    n_student = int(count * 0.75)
    n_staff = int(count * 0.15)
    n_visitor = count - n_student - n_staff
    for i in range(1, count + 1):
        if i <= n_student:
            ptype = 'STUDENT'
            dept = (i - 1) % 6 + 1
            student_no = '2024%02d%04d' % (dept, i)
            staff_no = None
            card_no = 'C1%08d' % (100000 + i)
        elif i <= n_student + n_staff:
            ptype = 'STAFF'
            dept = (i - n_student - 1) % 6 + 1
            student_no = None
            staff_no = 'T%05d' % (i - n_student)
            card_no = 'C2%08d' % (200000 + i)
        else:
            ptype = 'VISITOR'
            dept = None
            student_no = None
            staff_no = None
            card_no = 'C3%08d' % (300000 + i)
        id_card = '3201022005%08d' % (random.randint(0, 99999999))
        phone = '13%09d' % random.randint(0, 999999999)
        valid_from = '2024-09-01'
        # 少数人员卡片过期，用于演示卡片过期失败
        valid_to = '2026-06-30' if (ptype != 'VISITOR' and i % 37 == 0) else '2028-08-31'
        persons.append(dict(id=i, name=rand_name(used), person_type=ptype, student_no=student_no,
                            staff_no=staff_no, id_card=id_card, phone=phone, card_no=card_no,
                            dept_id=dept, valid_from=valid_from, valid_to=valid_to))
    return persons


def person_key(p):
    return p['card_no']


def sql_escape(s):
    if s is None:
        return 'NULL'
    return "'" + str(s).replace('\\', '\\\\').replace("'", "''") + "'"


def build(args):
    now = datetime.datetime.now()
    out = []
    out.append('USE campus_access;')
    out.append('')
    # 幂等清理：与 base_data.sql 配套，可重复执行，作为测试准入环境就绪脚本
    # 仅清理本脚本会写入的表；--no-person 模式不写 person，故不清理 person
    out.append('-- 幂等清理：可重复执行')
    out.append('DELETE FROM anomaly_handle_log;')
    out.append('DELETE FROM anomaly_record;')
    out.append('DELETE FROM watch_list;')
    out.append('DELETE FROM pass_record;')
    if not args.no_person:
        out.append('DELETE FROM person;')
    out.append('')
    if not args.no_person:
        persons = gen_persons(args.persons)
        out.append('-- 人员模拟数据（%d 人）' % len(persons))
        rows = []
        for p in persons:
            rows.append('(%d,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,1)' % (
                p['id'], sql_escape(p['name']), sql_escape(p['person_type']),
                sql_escape(p['student_no']), sql_escape(p['staff_no']), sql_escape(p['id_card']),
                sql_escape(p['phone']), sql_escape(p['card_no']), p['dept_id'] if p['dept_id'] else 'NULL',
                sql_escape(p['valid_from']), sql_escape(p['valid_to'])))
        for i in range(0, len(rows), 200):
            out.append('INSERT INTO person (id,name,person_type,student_no,staff_no,id_card,phone,card_no,dept_id,valid_from,valid_to,status) VALUES')
            out.append(',\n'.join(rows[i:i + 200]) + ';')
        out.append('')
        with open(args.person_cache, 'w', encoding='utf-8') as f:
            for p in persons:
                f.write('%d|%s|%s|%d|%s\n' % (p['id'], p['name'], p['person_type'], p['dept_id'] or 0, p['card_no']))
    else:
        persons = []
        with open(args.person_cache, 'r', encoding='utf-8') as f:
            for line in f:
                pid, name, ptype, dept, card = line.strip().split('|')
                persons.append(dict(id=int(pid), name=name, person_type=ptype, dept_id=int(dept) or None, card_no=card))

    today_str = datetime.date.today().isoformat()
    students = [p for p in persons if p['person_type'] in ('STUDENT', 'STAFF') and p['dept_id']
                and (not p.get('valid_to') or p['valid_to'] >= today_str)]
    ev_seq = [0]
    records = []

    def add_record(pass_time, point_id, direction, person=None, mode=None, result=None, fail_reason=None,
                   status='NORMAL', source='REALTIME', person_key_val=None, snapshot=None, event_id=None):
        ev_seq[0] += 1
        bid, cid, _ = POINTS[point_id]
        dev = DEVICE_BY_POINT[point_id]
        if event_id is None:
            event_id = 'EVT%06d%06d' % (int(pass_time.strftime('%m%d')), ev_seq[0])
        if mode is None:
            mode = random.choice(MODES)
        if result is None:
            result = 'FAIL' if random.random() < 0.04 else 'SUCCESS'
        if result == 'SUCCESS':
            fail_reason = None
        elif fail_reason is None:
            fail_reason = random.choices(FAIL_REASONS, weights=[4, 2, 3, 1])[0]
        if snapshot is None:
            r = random.random()
            if r < 0.7:
                snapshot = '/snapshots/snap%d.svg' % random.randint(1, 5)
            elif r < 0.78:
                snapshot = '/snapshots/missing-%d.jpg' % ev_seq[0]
            else:
                snapshot = None
        rec = dict(event_id=event_id, device_id=dev, device_code='DEV%03d' % dev, point_id=point_id,
                   building_id=bid, campus_id=cid,
                   dept_id=person['dept_id'] if person else None,
                   person_id=person['id'] if person else None,
                   person_key=person_key_val if person_key_val is not None else (person_key(person) if person else None),
                   person_name=person['name'] if person else None,
                   pass_time=pass_time, direction=direction, pass_mode=mode, pass_result=result,
                   fail_reason=fail_reason, snapshot_url=snapshot, status=status, source=source)
        records.append(rec)
        person_ = person
        return rec

    # ---------- 常规通行记录 ----------
    n_days = 14
    normal_target = max(0, args.records)
    per_day = max(1, normal_target // n_days)
    for d in range(n_days):
        day = (now - datetime.timedelta(days=d)).date()
        is_weekend = day.weekday() >= 5
        active_ratio = 0.35 if is_weekend else 0.72
        day_count = int(per_day * (0.7 if is_weekend else 1.0))
        # 每天选取部分人员通勤（每人约 5~7 条记录）
        pool_size = min(len(students), max(1, int(day_count / 6 * (0.8 if is_weekend else 1.0))))
        pool = random.sample(students, pool_size)
        times = []
        for p in pool:
            # 每人当天 1~5 条记录
            gate = random.choice(GATES) if random.random() < 0.85 else 1
            base_min = random.randint(6 * 60 + 30, 8 * 60 + 30)
            if d == 0:
                # 今天：只生成到当前时间之前的记录
                now_min = now.hour * 60 + now.minute
                if base_min > now_min - 20:
                    base_min = max(6 * 60, now_min - random.randint(45, 180))
            t = datetime.datetime.combine(day, datetime.time(base_min // 60, base_min % 60))
            stay_out = random.random() < 0.25
            if d == 0 and stay_out:
                stay_out = False  # 今天还未离开，保证“当前在校”有数据
            # 进校门
            add_record(t, gate, 'IN', p)
            # 校内若干进出
            moves = random.randint(1, 3)
            cur = t
            pts = [pt for pt in [2, 3, 5, 6, 8, 11, 4, 9] if POINTS[pt][1] == POINTS[gate][1]]
            if not pts:
                pts = [2, 3, 5, 6]
            for _ in range(moves):
                cur = cur + datetime.timedelta(minutes=random.randint(20, 90))
                if d == 0 and cur > now:
                    break
                pt = random.choice(pts)
                add_record(cur, pt, 'IN', p)
                cur = cur + datetime.timedelta(minutes=random.randint(15, 100))
                if d == 0 and cur > now:
                    break
                add_record(cur, pt, 'OUT', p)
            if not stay_out:
                cur = min(cur + datetime.timedelta(minutes=random.randint(40, 180)), datetime.datetime.combine(day, datetime.time(22, 0)))
                if d == 0 and cur > now:
                    if now_min - (t.hour * 60 + t.minute) > 60:
                        cur = now - datetime.timedelta(minutes=random.randint(5, 40))
                    else:
                        continue
                add_record(cur, gate, 'OUT', p)
        # 保证每天记录数接近目标
        while len([r for r in records if r['pass_time'].date() == day and r['status'] == 'NORMAL' and r['source'] != 'SCENARIO']) < day_count and d != 0:
            p = random.choice(students)
            h = random.randint(8, 21)
            t = datetime.datetime.combine(day, datetime.time(h, random.randint(0, 59)))
            pt = random.choice([1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11])
            add_record(t, pt, random.choice(['IN', 'OUT']), p, result='SUCCESS')
        # 若今天记录过少则补几条
        if d == 0:
            today_normal = len([r for r in records if r['pass_time'].date() == day])
            need = max(0, int(per_day * 0.5) - today_normal)
            for _ in range(need):
                p = random.choice(students)
                mins = max(1, (now.hour * 60 + now.minute) - 6 * 60 - 5)
                t = now - datetime.timedelta(minutes=random.randint(1, mins))
                pt = random.choice([1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11])
                add_record(t, pt, random.choice(['IN', 'OUT']), p, result='SUCCESS')

    # ---------- 未匹配（待认领）记录 ----------
    pending_records = []
    for i in range(50):
        day_off = random.randint(0, 6)
        t = now - datetime.timedelta(days=day_off, minutes=random.randint(5, 600))
        if t < now - datetime.timedelta(days=day_off + 1):
            pass
        if day_off == 0 and t > now:
            t = now - datetime.timedelta(minutes=random.randint(1, 120))
        key_val = 'UNKNOWN-%04d' % (9000 + i)
        rec = add_record(t, random.choice([1, 7, 10, 2, 4]), random.choice(['IN', 'OUT']),
                         person=None, person_key_val=key_val, mode=random.choice(['CARD', 'QRCODE']),
                         status='PENDING_CLAIM', source='REALTIME', result='SUCCESS')
        rec['scenario'] = 'pending'
        pending_records.append(rec)

    # ---------- 已作废记录 ----------
    for i in range(8):
        t = now - datetime.timedelta(days=random.randint(0, 3), minutes=random.randint(10, 600))
        if t > now:
            t = now - datetime.timedelta(minutes=random.randint(10, 120))
        rec = add_record(t, random.choice([1, 2, 7, 10]), random.choice(['IN', 'OUT']), person=random.choice(students),
                         status='VOID', source='IMPORT', result='SUCCESS')
        rec['handle_opinion'] = '字段缺失且无法补齐，作废处理'
        rec['handle_user'] = 'security'
        rec['handle_time'] = t

    # ---------- 6 类异常样本 ----------
    anomaly_rows = []
    anomaly_no = [0]

    def add_anomaly(rule_id, rule_type, rec, level='MEDIUM', handled=False, handle_type=None, opinion=None,
                    handle_time=None, handler='保卫处管理员'):
        anomaly_no[0] += 1
        occur = rec['pass_time']
        no = 'AN%s%04d' % (occur.strftime('%m%d'), anomaly_no[0])
        row = dict(anomaly_no=no, rule_id=rule_id, rule_type=rule_type, rec=rec,
                   occur_time=occur, level=level, handled=handled, handle_type=handle_type,
                   opinion=opinion, handle_time=handle_time, handler=handler)
        anomaly_rows.append(row)
        return row

    # 1 无权限通行：4 条
    for i in range(4):
        p = random.choice(students)
        t = now - datetime.timedelta(hours=random.randint(1, 20), minutes=random.randint(0, 50))
        if t > now:
            t = now - datetime.timedelta(minutes=random.randint(20, 120))
        rec = add_record(t, random.choice([2, 5, 6]), random.choice(['IN', 'OUT']), p, result='FAIL',
                         fail_reason='NO_PERMISSION')
        add_anomaly(1, 'NO_PERMISSION', rec, level='HIGH' if i < 2 else 'MEDIUM',
                    handled=(i == 3), handle_type='VERIFY' if i == 3 else None,
                    opinion='已核实：人员卡片权限未开通，已补办权限' if i == 3 else None,
                    handle_time=(t + datetime.timedelta(hours=1)) if i == 3 else None)

    # 2 非工作时段通行：4 条（昨日 22:00 之后 / 今日 06:00 之前）
    for i in range(4):
        p = random.choice(students)
        y = now.date() - datetime.timedelta(days=1)
        h = random.choice([22, 23, 0, 5])
        base_date = y if h in (22, 23) else now.date()
        t = datetime.datetime.combine(base_date, datetime.time(h, random.randint(5, 55)))
        if t > now:
            t = now - datetime.timedelta(minutes=random.randint(30, 90))
        rec = add_record(t, random.choice([1, 7, 10, 4]), random.choice(['IN', 'OUT']), p, result='SUCCESS')
        add_anomaly(2, 'OFF_HOURS', rec, level='MEDIUM', handled=(i == 3), handle_type='NOTIFY' if i == 3 else None,
                    opinion='已通知辅导员核实晚归情况' if i == 3 else None,
                    handle_time=(t + datetime.timedelta(hours=2)) if i == 3 else None)

    # 3 短时多次验证失败：4 组，每组同人 3 次失败在 5 分钟内，第 3 条命中
    for i in range(4):
        p = random.choice(students)
        t0 = now - datetime.timedelta(hours=random.randint(2, 30), minutes=random.randint(0, 40))
        if t0 > now:
            t0 = now - datetime.timedelta(minutes=random.randint(60, 200))
        pt = random.choice([2, 3, 5, 1])
        for k in range(3):
            t = t0 + datetime.timedelta(minutes=k)
            rec = add_record(t, pt, 'IN', p, mode='CARD', result='FAIL', fail_reason='VERIFY_FAILED')
            if k == 2:
                add_anomaly(3, 'MULTI_FAIL', rec, level='HIGH')

    # 4 连续进入/反向通行：4 组，同人同点位 30 分钟内连续同向
    for i in range(4):
        p = random.choice(students)
        t0 = now - datetime.timedelta(hours=random.randint(1, 50), minutes=random.randint(0, 30))
        if t0 > now:
            t0 = now - datetime.timedelta(minutes=random.randint(60, 200))
        pt = random.choice([1, 4, 7, 10])
        direction = random.choice(['IN', 'OUT'])
        r1 = add_record(t0, pt, direction, p, result='SUCCESS')
        r2 = add_record(t0 + datetime.timedelta(minutes=random.randint(5, 25)), pt, direction, p, result='SUCCESS')
        add_anomaly(4, 'REVERSE_PASS', r2, level='MEDIUM')

    # 5 黑名单命中：2 名关注名单人员，共 4 条
    watch_persons = [students[4], students[32]]
    watch_rows = []
    for i, p in enumerate(watch_persons):
        watch_rows.append(dict(person_id=p['id'], person_name=p['name'], person_no=p.get('student_no') or p.get('staff_no'),
                               dept_id=p['dept_id'], reason='重点关注人员（模拟）', valid_from=now - datetime.timedelta(days=5),
                               valid_to=None, status='ACTIVE', remark='演示数据', created_by='admin'))
        for k in range(2):
            t = now - datetime.timedelta(hours=random.randint(1, 40), minutes=random.randint(0, 50))
            if t > now:
                t = now - datetime.timedelta(minutes=random.randint(30, 150))
            rec = add_record(t, random.choice([1, 7, 10]), random.choice(['IN', 'OUT']), p, result='SUCCESS',
                             snapshot='/snapshots/snap1.svg')
            add_anomaly(5, 'BLACKLIST', rec, level='HIGH',
                        handled=(i == 0 and k == 0), handle_type='NOTIFY' if (i == 0 and k == 0) else None,
                        opinion='已通知保卫处关注其行踪' if (i == 0 and k == 0) else None,
                        handle_time=(t + datetime.timedelta(hours=1)) if (i == 0 and k == 0) else None)

    # 6 陌生人员：全部待认领样本（无法匹配人员）都应命中陌生人员规则
    for rec in pending_records:
        add_anomaly(6, 'STRANGER', rec, level='MEDIUM')

    # ---------- 输出记录 SQL ----------
    out.append('-- 通行记录模拟数据（%d 条）' % len(records))
    head = ('INSERT INTO pass_record (event_id,device_id,device_code,point_id,building_id,campus_id,dept_id,'
            'person_id,person_key,person_name,pass_time,direction,pass_mode,pass_result,fail_reason,snapshot_url,'
            'status,source,handle_opinion,handle_user,handle_time,created_at) VALUES')
    rows = []
    for r in records:
        rows.append('(%s,%d,%s,%d,%d,%d,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s,%s)' % (
            sql_escape(r['event_id']), r['device_id'], sql_escape(r['device_code']), r['point_id'],
            r['building_id'], r['campus_id'], r['dept_id'] if r['dept_id'] else 'NULL',
            r['person_id'] if r['person_id'] else 'NULL', sql_escape(r['person_key']),
            sql_escape(r['person_name']), sql_escape(dt_str(r['pass_time'])), sql_escape(r['direction']),
            sql_escape(r['pass_mode']), sql_escape(r['pass_result']), sql_escape(r['fail_reason']),
            sql_escape(r['snapshot_url']), sql_escape(r['status']), sql_escape(r['source']),
            sql_escape(r.get('handle_opinion')), sql_escape(r.get('handle_user')),
            sql_escape(dt_str(r['handle_time'])) if r.get('handle_time') else 'NULL',
            sql_escape(dt_str(r['pass_time']))))
    for i in range(0, len(rows), 400):
        out.append(head)
        out.append(',\n'.join(rows[i:i + 400]) + ';')
    out.append('')

    # 关注名单
    if watch_rows:
        out.append('-- 关注名单模拟数据（2 条）')
        wrows = []
        for w in watch_rows:
            wrows.append('(%d,%s,%s,%d,%s,%s,%s,%s,%s,%s)' % (
                w['person_id'], sql_escape(w['person_name']), sql_escape(w['person_no']), w['dept_id'],
                sql_escape(w['reason']), sql_escape(dt_str(w['valid_from'])), 'NULL', sql_escape(w['status']),
                sql_escape(w['remark']), sql_escape(w['created_by'])))
        out.append('INSERT INTO watch_list (person_id,person_name,person_no,dept_id,reason,valid_from,valid_to,status,remark,created_by) VALUES ' + ','.join(wrows) + ';')
        out.append('')

    # 异常记录（依赖 pass_record.event_id 关联回查 id，使用 SELECT 子查询）
    out.append('-- 异常记录模拟数据（%d 条）' % len(anomaly_rows))
    for a in anomaly_rows:
        rec = a['rec']
        handled_sql = 'HANDLED' if a['handled'] else 'PENDING'
        ht = sql_escape(a['handle_type'])
        op = sql_escape(a['opinion'])
        htime = sql_escape(dt_str(a['handle_time'])) if a['handle_time'] else 'NULL'
        out.append(
            "INSERT INTO anomaly_record (anomaly_no,rule_id,rule_type,record_id,event_id,person_id,person_name,dept_id,"
            "point_id,point_name,occur_time,level,status,handle_type,handle_opinion,handle_user_name,handle_time,created_at) "
            "SELECT %s,%d,%s,r.id,r.event_id,r.person_id,r.person_name,r.dept_id,r.point_id,%s,r.pass_time,%s,%s,%s,%s,%s,%s,%s "
            "FROM pass_record r WHERE r.event_id=%s;" % (
                sql_escape(a['anomaly_no']), a['rule_id'], sql_escape(a['rule_type']),
                sql_escape(POINT_NAME[rec['point_id']]), sql_escape(a['level']), sql_escape(handled_sql),
                ht if a['handled'] else 'NULL', op if a['handled'] else 'NULL',
                sql_escape(a['handler']) if a['handled'] else 'NULL',
                htime, sql_escape(dt_str(a['occur_time'])), sql_escape(rec['event_id'])))
        if a['handled']:
            out.append(
                "INSERT INTO anomaly_handle_log (anomaly_id,action,handle_type,opinion,operator_name,created_at) "
                "SELECT id,'HANDLE',%s,%s,%s,%s FROM anomaly_record WHERE anomaly_no=%s;" % (
                    ht, op, sql_escape(a['handler']), htime, sql_escape(a['anomaly_no'])))

    out.append('')
    out.append('-- 设备最近上报时间（用于在线状态判定）')
    out.append("UPDATE access_device d SET last_report_time = (SELECT MAX(pass_time) FROM pass_record r WHERE r.device_id = d.id) WHERE d.id <= 11;")
    out.append("UPDATE access_device SET last_report_time = DATE_SUB(NOW(), INTERVAL 30 MINUTE) WHERE id = 11;")
    out.append("UPDATE access_device SET status = 0 WHERE id = 12;")
    # 设备 10、11 离线（last_report_time 较早）
    out.append("UPDATE access_device SET last_report_time = DATE_SUB(NOW(), INTERVAL 3 HOUR) WHERE id = 10;")
    out.append("UPDATE access_device SET last_report_time = DATE_SUB(NOW(), INTERVAL 2 HOUR) WHERE id = 11;")
    return '\n'.join(out) + '\n', len(persons), len(records), len(anomaly_rows)


if __name__ == '__main__':
    ap = argparse.ArgumentParser()
    ap.add_argument('--out', default='sql/mock_data.sql')
    ap.add_argument('--person-cache', default='tools/.persons_cache.txt')
    ap.add_argument('--persons', type=int, default=240)
    ap.add_argument('--records', type=int, default=6000)
    ap.add_argument('--no-person', action='store_true')
    args = ap.parse_args()
    sql, np_, nr, na = build(args)
    with open(args.out, 'w', encoding='utf-8') as f:
        f.write(sql)
    print('generated %s: persons=%d records=%d anomalies=%d' % (args.out, np_, nr, na))
