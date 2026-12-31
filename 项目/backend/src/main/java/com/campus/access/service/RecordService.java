package com.campus.access.service;

import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.campus.access.common.BusinessException;
import com.campus.access.common.MaskUtil;
import com.campus.access.common.PageResult;
import com.campus.access.common.TimeUtil;
import com.campus.access.dto.RecordQuery;
import com.campus.access.dto.RecordVO;
import com.campus.access.entity.AccessPoint;
import com.campus.access.entity.AnomalyRecord;
import com.campus.access.entity.Building;
import com.campus.access.entity.Campus;
import com.campus.access.entity.PassRecord;
import com.campus.access.entity.Person;
import com.campus.access.entity.SysDepartment;
import com.campus.access.mapper.AccessPointMapper;
import com.campus.access.mapper.AnomalyRecordMapper;
import com.campus.access.mapper.BuildingMapper;
import com.campus.access.mapper.CampusMapper;
import com.campus.access.mapper.PassRecordMapper;
import com.campus.access.mapper.PersonMapper;
import com.campus.access.mapper.SysDepartmentMapper;
import com.campus.access.security.UserSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class RecordService {

    private final PassRecordMapper recordMapper;
    private final PersonMapper personMapper;
    private final SysDepartmentMapper deptMapper;
    private final CampusMapper campusMapper;
    private final BuildingMapper buildingMapper;
    private final AccessPointMapper pointMapper;
    private final AnomalyRecordMapper anomalyRecordMapper;
    private final ParamService paramService;
    private final DictService dictService;
    private final AccessGuard accessGuard;
    private final OperationLogService operationLogService;

    public RecordQuery buildQuery(Map<String, String> p, String action) {
        RecordQuery q = new RecordQuery();
        int defaultDays = paramService.getInt("default_query_days", 7);
        int maxDays = Math.min(paramService.getInt("max_query_days", 90), 365);
        LocalDateTime start = TimeUtil.parseDateTime(s(p.get("startTime")));
        LocalDateTime end = TimeUtil.parseDateTimeEnd(s(p.get("endTime")));
        LocalDateTime now = LocalDateTime.now();
        if (start == null && end == null) {
            end = now;
            start = now.minusDays(defaultDays);
        } else if (start == null) {
            start = end.minusDays(defaultDays);
        } else if (end == null) {
            end = now;
        }
        if (start.isAfter(end)) {
            throw new BusinessException("开始时间不能晚于结束时间");
        }
        if (Duration.between(start, end).toMinutes() > maxDays * 1440L) {
            throw new BusinessException("查询时间跨度超过上限（" + maxDays + " 天），请缩小时间范围");
        }
        q.setStartTime(start);
        q.setEndTime(end);
        q.setStartTimeStr(TimeUtil.format(start));
        q.setEndTimeStr(TimeUtil.format(end));

        Long reqDept = lng(p.get("deptId"));
        q.setDeptId(accessGuard.effectiveDeptId(reqDept, action));
        q.setName(trim(p.get("name")));
        q.setPersonCode(trim(p.get("personCode")));
        q.setCampusId(lng(p.get("campusId")));
        q.setBuildingId(lng(p.get("buildingId")));
        q.setPointId(lng(p.get("pointId")));
        q.setPersonId(lng(p.get("personId")));
        String direction = dictService.resolve("direction", trim(p.get("direction")));
        q.setDirection(direction);
        String mode = dictService.resolve("pass_mode", trim(p.get("passMode")));
        q.setPassMode(mode);
        String result = dictService.resolve("pass_result", trim(p.get("passResult")));
        q.setPassResult(result);
        String failReason = dictService.resolve("fail_reason", trim(p.get("failReason")));
        q.setFailReason(failReason);
        String status = trim(p.get("status"));
        if (status != null && !status.isEmpty()) {
            if (!status.equals("NORMAL") && !status.equals("PENDING_CLAIM") && !status.equals("VOID")) {
                throw new BusinessException("记录状态不合法");
            }
            q.setStatus(status);
        }
        String source = trim(p.get("source"));
        if (source != null && !source.isEmpty()) {
            if (!source.equals("REALTIME") && !source.equals("IMPORT") && !source.equals("REPLAY")) {
                throw new BusinessException("数据来源不合法");
            }
            q.setSource(source);
        }
        Map<String, String> cols = Map.of("passTime", "r.pass_time", "id", "r.id",
                "personName", "COALESCE(r.person_name, p.name)");
        String sortField = s(p.get("sortField"));
        String kind = sortField != null && cols.containsKey(sortField) ? sortField : "passTime";
        String col = cols.get(kind);
        String dir = "asc".equalsIgnoreCase(s(p.get("sortOrder"))) ? "ASC" : "DESC";
        q.setSortKind(kind);
        q.setSortDesc("DESC".equals(dir));
        if ("r.id".equals(col)) {
            q.setOrderBy("r.id " + dir);
        } else {
            q.setOrderBy(col + " " + dir + ", r.id " + dir);
        }
        return q;
    }

    public PageResult<RecordVO> queryPage(RecordQuery q, long page, long size) {
        long p = Math.max(1, page);
        long sz = Math.min(Math.max(1, size), 100);
        long total = recordMapper.selectRecordCount(q);
        List<RecordVO> records = new ArrayList<>();
        if (total > 0) {
            long offset = Math.max(0, (p - 1) * sz);
            List<Long> ids = recordMapper.selectRecordIdPage(q, offset, (int) sz);
            if (!ids.isEmpty()) {
                records = recordMapper.selectRecordByIds(q, ids);
            }
        }
        for (RecordVO vo : records) {
            accessGuard.maskRecord(vo);
        }
        return new PageResult<>(records, total, p, sz);
    }

    /** keyset 深分页：基于上一页最后一条记录的(pass_time,id)游标翻页，避免大偏移量扫描 */
    public PageResult<RecordVO> queryPageAfter(RecordQuery q, LocalDateTime cursorTime, Long cursorId, long size) {
        long sz = Math.min(Math.max(1, size), 100);
        List<RecordVO> list = recordMapper.selectRecordAfter(q, cursorTime, cursorId, sz);
        for (RecordVO vo : list) {
            accessGuard.maskRecord(vo);
        }
        long total = recordMapper.selectRecordCount(q);
        return new PageResult<>(list, total, 0, sz);
    }

    public List<RecordVO> queryListByCursor(RecordQuery q, RecordVO cursor, int limit, boolean maskAlways) {
        String sortKind = q.getSortKind() == null ? "passTime" : q.getSortKind();
        boolean desc = q.getSortDesc() == null || q.getSortDesc();
        List<RecordVO> list = recordMapper.selectRecordListByCursor(q, cursor, sortKind, desc, limit);
        for (RecordVO vo : list) {
            if (maskAlways) {
                String rawIdCard = vo.getIdCard();
                if (rawIdCard != null && rawIdCard.equals(vo.getPersonNo())) {
                    vo.setPersonNo(MaskUtil.mask(rawIdCard));
                }
                vo.setIdCard(MaskUtil.mask(rawIdCard));
                vo.setPhone(MaskUtil.mask(vo.getPhone()));
            } else {
                accessGuard.maskRecord(vo);
            }
        }
        return list;
    }

    public long count(RecordQuery q) {
        return recordMapper.selectRecordCount(q);
    }

    public String conditionText(RecordQuery q) {
        List<String> parts = new ArrayList<>();
        parts.add("时间:" + TimeUtil.format(q.getStartTime()) + "~" + TimeUtil.format(q.getEndTime()));
        if (notBlank(q.getName())) {
            parts.add("姓名:" + q.getName());
        }
        if (notBlank(q.getPersonCode())) {
            parts.add("人员标识:" + q.getPersonCode());
        }
        if (q.getDeptId() != null) {
            SysDepartment d = deptMapper.selectById(q.getDeptId());
            if (d != null) {
                parts.add("院系:" + d.getDeptName());
            }
        }
        if (q.getCampusId() != null) {
            Campus c = campusMapper.selectById(q.getCampusId());
            if (c != null) {
                parts.add("校区:" + c.getCampusName());
            }
        }
        if (q.getBuildingId() != null) {
            Building b = buildingMapper.selectById(q.getBuildingId());
            if (b != null) {
                parts.add("楼宇:" + b.getBuildingName());
            }
        }
        if (q.getPointId() != null) {
            AccessPoint p = pointMapper.selectById(q.getPointId());
            if (p != null) {
                parts.add("点位:" + p.getPointName());
            }
        }
        if (notBlank(q.getDirection())) {
            parts.add("方向:" + dictService.name("direction", q.getDirection()));
        }
        if (notBlank(q.getPassMode())) {
            parts.add("方式:" + dictService.name("pass_mode", q.getPassMode()));
        }
        if (notBlank(q.getPassResult())) {
            parts.add("结果:" + dictService.name("pass_result", q.getPassResult()));
        }
        if (notBlank(q.getFailReason())) {
            parts.add("失败原因:" + dictService.name("fail_reason", q.getFailReason()));
        }
        if (notBlank(q.getStatus())) {
            String st = switch (q.getStatus()) {
                case "NORMAL" -> "正常";
                case "PENDING_CLAIM" -> "待认领";
                case "VOID" -> "已作废";
                default -> q.getStatus();
            };
            parts.add("记录状态:" + st);
        }
        return String.join("；", parts);
    }

    public Map<String, Object> detail(Long id) {
        RecordVO vo = recordMapper.selectRecordDetail(id);
        if (vo == null) {
            throw new BusinessException(404, "通行记录不存在");
        }
        UserSession session = accessGuard.current();
        if (!session.isAllScope()) {
            accessGuard.requireDeptAccess(vo.getDeptId(), "查看通行记录详情(ID=" + id + ")");
        }
        accessGuard.maskRecord(vo);
        List<RecordVO> nearby = new ArrayList<>();
        if (vo.getDeviceId() != null && vo.getPassTime() != null) {
            List<RecordVO> rawNearby = recordMapper.selectNearby(vo.getDeviceId(), vo.getPassTime(), id);
            for (RecordVO n : rawNearby) {
                if (session.isAllScope() || Objects.equals(n.getDeptId(), session.getDeptId())) {
                    accessGuard.maskRecord(n);
                    nearby.add(n);
                }
            }
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("record", vo);
        res.put("nearby", nearby);
        return res;
    }

    public Map<String, Object> trace(Long personId, String startDateStr, String endDateStr) {
        if (personId == null) {
            throw new BusinessException("请选择人员");
        }
        Person person = personMapper.selectById(personId);
        if (person == null) {
            throw new BusinessException(404, "人员不存在");
        }
        accessGuard.requireDeptAccess(person.getDeptId(), "查询人员轨迹(personId=" + personId + ")");
        int maxDays = paramService.getInt("trace_max_days", 31);
        LocalDate endDate = TimeUtil.parseDate(endDateStr);
        LocalDate startDate = TimeUtil.parseDate(startDateStr);
        if (startDate == null && endDate == null) {
            endDate = LocalDate.now();
            startDate = endDate.minusDays(paramService.getInt("default_query_days", 7) - 1L);
        } else if (startDate == null) {
            startDate = endDate;
        } else if (endDate == null) {
            endDate = startDate;
        }
        if (startDate.isAfter(endDate)) {
            throw new BusinessException("开始日期不能晚于结束日期");
        }
        long days = java.time.temporal.ChronoUnit.DAYS.between(startDate, endDate) + 1;
        if (days > maxDays) {
            throw new BusinessException("轨迹查询日期跨度不能超过 " + maxDays + " 天");
        }
        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.atTime(LocalTime.MAX);
        List<RecordVO> records = recordMapper.selectTrace(personId, start, end);
        Map<String, List<RecordVO>> byDay = new LinkedHashMap<>();
        Map<String, Map<String, Object>> pointStats = new LinkedHashMap<>();
        for (RecordVO r : records) {
            accessGuard.maskRecord(r);
            String day = r.getPassTime().toLocalDate().toString();
            byDay.computeIfAbsent(day, k -> new ArrayList<>()).add(r);
            String pn = r.getPointName() == null ? "未知点位" : r.getPointName();
            Map<String, Object> stat = pointStats.computeIfAbsent(pn, k -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("pointName", pn);
                m.put("firstTime", null);
                m.put("lastTime", null);
                m.put("firstDirection", null);
                m.put("lastDirection", null);
                m.put("count", 0);
                return m;
            });
            stat.put("count", (Integer) stat.get("count") + 1);
            if (stat.get("firstTime") == null) {
                stat.put("firstTime", TimeUtil.format(r.getPassTime()));
                stat.put("firstDirection", r.getDirection());
            }
            stat.put("lastTime", TimeUtil.format(r.getPassTime()));
            stat.put("lastDirection", r.getDirection());
        }
        List<Map<String, Object>> daysList = new ArrayList<>();
        for (Map.Entry<String, List<RecordVO>> e : byDay.entrySet()) {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("date", e.getKey());
            d.put("count", e.getValue().size());
            d.put("records", e.getValue());
            daysList.add(d);
        }
        // 人员信息脱敏输出
        Person masked = new Person();
        masked.setId(person.getId());
        masked.setName(person.getName());
        masked.setPersonType(person.getPersonType());
        masked.setStudentNo(person.getStudentNo());
        masked.setStaffNo(person.getStaffNo());
        masked.setCardNo(person.getCardNo());
        masked.setDeptId(person.getDeptId());
        SysDepartment dept = person.getDeptId() == null ? null : deptMapper.selectById(person.getDeptId());
        masked.setDeptName(dept == null ? null : dept.getDeptName());
        masked.setIdCard(person.getIdCard());
        masked.setPhone(person.getPhone());
        accessGuard.maskPerson(masked);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("person", masked);
        res.put("total", records.size());
        res.put("days", daysList);
        res.put("pointStats", new ArrayList<>(pointStats.values()));
        return res;
    }

    @Transactional
    public void claim(Long recordId, Long personId, String opinion) {
        PassRecord record = recordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException(404, "通行记录不存在");
        }
        if (!"PENDING_CLAIM".equals(record.getStatus())) {
            throw new BusinessException("仅待认领记录可执行认领，当前状态：" + record.getStatus());
        }
        if (personId == null) {
            throw new BusinessException("请选择要认领的人员");
        }
        if (opinion == null || opinion.trim().isEmpty()) {
            throw new BusinessException("请填写认领依据");
        }
        Person person = personMapper.selectById(personId);
        if (person == null) {
            throw new BusinessException("人员不存在");
        }
        PassRecord upd = new PassRecord();
        upd.setId(recordId);
        upd.setPersonId(personId);
        upd.setPersonName(person.getName());
        upd.setDeptId(person.getDeptId());
        upd.setStatus("NORMAL");
        upd.setHandleOpinion(opinion.trim());
        upd.setHandleUser(accessGuard.current().getUsername());
        upd.setHandleTime(LocalDateTime.now());
        recordMapper.updateById(upd);
        anomalyRecordMapper.update(null, new LambdaUpdateWrapper<AnomalyRecord>()
                .eq(AnomalyRecord::getRecordId, recordId)
                .set(AnomalyRecord::getPersonId, personId)
                .set(AnomalyRecord::getPersonName, person.getName())
                .set(AnomalyRecord::getDeptId, person.getDeptId()));
        operationLogService.log("DATA_CLAIM", "待认领处理",
                "认领记录 ID=" + recordId + "（事件号 " + record.getEventId() + "）→ 人员 " + person.getName() + "(" + personId + ")，依据：" + opinion.trim());
    }

    @Transactional
    public void voidRecord(Long recordId, String opinion) {
        PassRecord record = recordMapper.selectById(recordId);
        if (record == null) {
            throw new BusinessException(404, "通行记录不存在");
        }
        if (!"PENDING_CLAIM".equals(record.getStatus())) {
            throw new BusinessException("仅待认领记录可作废，当前状态：" + record.getStatus());
        }
        if (opinion == null || opinion.trim().isEmpty()) {
            throw new BusinessException("请填写作废依据");
        }
        PassRecord upd = new PassRecord();
        upd.setId(recordId);
        upd.setStatus("VOID");
        upd.setHandleOpinion(opinion.trim());
        upd.setHandleUser(accessGuard.current().getUsername());
        upd.setHandleTime(LocalDateTime.now());
        recordMapper.updateById(upd);
        operationLogService.log("DATA_CLAIM", "待认领处理",
                "记录 ID=" + recordId + "（事件号 " + record.getEventId() + "）标记作废，依据：" + opinion.trim());
    }

    private static String s(String v) {
        return v == null ? null : v.trim();
    }

    private static String trim(String v) {
        if (v == null) {
            return null;
        }
        String t = v.trim();
        return t.isEmpty() ? null : t;
    }

    private static boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }

    private static Long lng(String v) {
        if (v == null || v.trim().isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(v.trim());
        } catch (NumberFormatException e) {
            throw new BusinessException("参数格式错误：" + v);
        }
    }
}
