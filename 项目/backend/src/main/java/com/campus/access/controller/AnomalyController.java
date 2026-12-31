package com.campus.access.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.access.common.BusinessException;
import com.campus.access.common.PageResult;
import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.common.TimeUtil;
import com.campus.access.dto.RecordVO;
import com.campus.access.entity.AccessPoint;
import com.campus.access.entity.AnomalyHandleLog;
import com.campus.access.entity.AnomalyRecord;
import com.campus.access.entity.AnomalyRule;
import com.campus.access.entity.Person;
import com.campus.access.entity.SysDepartment;
import com.campus.access.entity.WatchList;
import com.campus.access.mapper.AccessPointMapper;
import com.campus.access.mapper.AnomalyHandleLogMapper;
import com.campus.access.mapper.AnomalyRecordMapper;
import com.campus.access.mapper.AnomalyRuleMapper;
import com.campus.access.mapper.PassRecordMapper;
import com.campus.access.mapper.PersonMapper;
import com.campus.access.mapper.SysDepartmentMapper;
import com.campus.access.mapper.WatchListMapper;
import com.campus.access.security.UserSession;
import com.campus.access.service.AccessGuard;
import com.campus.access.service.DictService;
import com.campus.access.service.OperationLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class AnomalyController {

    private final AnomalyRuleMapper ruleMapper;
    private final AnomalyRecordMapper anomalyMapper;
    private final AnomalyHandleLogMapper handleLogMapper;
    private final WatchListMapper watchListMapper;
    private final PersonMapper personMapper;
    private final AccessPointMapper pointMapper;
    private final PassRecordMapper recordMapper;
    private final SysDepartmentMapper deptMapper;
    private final DictService dictService;
    private final AccessGuard accessGuard;
    private final OperationLogService operationLogService;

    // ==================== 异常规则 ====================

    @GetMapping("/anomaly-rules")
    @RequirePerm({"anomaly:view", "anomaly:rule", "anomaly:handle"})
    public Result<List<AnomalyRule>> rules() {
        return Result.ok(ruleMapper.selectList(new LambdaQueryWrapper<AnomalyRule>()
                .orderByAsc(AnomalyRule::getPriority).orderByAsc(AnomalyRule::getId)));
    }

    @PostMapping("/anomaly-rules")
    @RequirePerm("anomaly:rule")
    public Result<Void> addRule(@RequestBody AnomalyRule body) {
        validateRule(body);
        AnomalyRule r = new AnomalyRule();
        r.setRuleCode("R" + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        r.setRuleType(body.getRuleType());
        r.setRuleName(body.getRuleName().trim());
        r.setPointIds(normalizePoints(body.getPointIds()));
        r.setThresholdCount(body.getThresholdCount());
        r.setThresholdMinutes(body.getThresholdMinutes());
        r.setStartTime(body.getStartTime());
        r.setEndTime(body.getEndTime());
        r.setEnabled(body.getEnabled() == null ? 1 : body.getEnabled());
        r.setPriority(body.getPriority() == null ? 10 : body.getPriority());
        r.setRemark(body.getRemark());
        ruleMapper.insert(r);
        operationLogService.log("RULE_CHANGE", "异常规则", "新增异常规则 " + r.getRuleName() + "(" + r.getRuleType() + ")，启用=" + r.getEnabled());
        return Result.ok();
    }

    @PutMapping("/anomaly-rules/{id}")
    @RequirePerm("anomaly:rule")
    public Result<Void> updateRule(@PathVariable Long id, @RequestBody AnomalyRule body) {
        AnomalyRule old = ruleMapper.selectById(id);
        if (old == null) {
            throw new BusinessException(404, "规则不存在");
        }
        validateRule(body);
        AnomalyRule upd = new AnomalyRule();
        upd.setId(id);
        upd.setRuleType(body.getRuleType());
        upd.setRuleName(body.getRuleName().trim());
        upd.setPointIds(normalizePoints(body.getPointIds()));
        upd.setThresholdCount(body.getThresholdCount());
        upd.setThresholdMinutes(body.getThresholdMinutes());
        upd.setStartTime(body.getStartTime());
        upd.setEndTime(body.getEndTime());
        upd.setEnabled(body.getEnabled() == null ? old.getEnabled() : body.getEnabled());
        upd.setPriority(body.getPriority() == null ? old.getPriority() : body.getPriority());
        upd.setRemark(body.getRemark());
        ruleMapper.updateById(upd);
        operationLogService.log("RULE_CHANGE", "异常规则",
                "修改异常规则 " + old.getRuleName() + "，启用=" + upd.getEnabled()
                        + "，阈值=" + upd.getThresholdCount() + "/" + upd.getThresholdMinutes()
                        + "，时段=" + upd.getStartTime() + "-" + upd.getEndTime());
        return Result.ok();
    }

    @PutMapping("/anomaly-rules/{id}/status")
    @RequirePerm("anomaly:rule")
    public Result<Void> updateRuleStatus(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        AnomalyRule old = ruleMapper.selectById(id);
        if (old == null) {
            throw new BusinessException(404, "规则不存在");
        }
        Integer enabled = body.get("enabled") == null ? null : Integer.parseInt(String.valueOf(body.get("enabled")));
        if (enabled == null || (enabled != 0 && enabled != 1)) {
            throw new BusinessException("启用状态参数错误");
        }
        AnomalyRule upd = new AnomalyRule();
        upd.setId(id);
        upd.setEnabled(enabled);
        ruleMapper.updateById(upd);
        operationLogService.log("RULE_CHANGE", "异常规则",
                (enabled == 1 ? "启用" : "停用") + "异常规则 " + old.getRuleName() + "(" + old.getRuleType() + ")");
        return Result.ok();
    }

    @DeleteMapping("/anomaly-rules/{id}")
    @RequirePerm("anomaly:rule")
    public Result<Void> deleteRule(@PathVariable Long id) {
        AnomalyRule old = ruleMapper.selectById(id);
        if (old == null) {
            throw new BusinessException(404, "规则不存在");
        }
        if (anomalyMapper.selectCount(new LambdaQueryWrapper<AnomalyRecord>().eq(AnomalyRecord::getRuleId, id)) > 0) {
            throw new BusinessException("该规则已产生异常记录，不得删除，仅可停用");
        }
        ruleMapper.deleteById(id);
        operationLogService.log("RULE_CHANGE", "异常规则", "删除异常规则 " + old.getRuleName());
        return Result.ok();
    }

    private void validateRule(AnomalyRule body) {
        if (body.getRuleName() == null || body.getRuleName().trim().isEmpty()) {
            throw new BusinessException("规则名称必填");
        }
        String type = dictService.resolve("anomaly_type", body.getRuleType());
        if (type == null) {
            throw new BusinessException("规则类型不合法");
        }
        body.setRuleType(type);
        if ("MULTI_FAIL".equals(type)) {
            if (body.getThresholdCount() == null || body.getThresholdCount() < 1 || body.getThresholdCount() > 60) {
                throw new BusinessException("失败次数阈值应在 1~60 之间");
            }
            if (body.getThresholdMinutes() == null || body.getThresholdMinutes() < 1 || body.getThresholdMinutes() > 1440) {
                throw new BusinessException("时间窗口（分钟）应在 1~1440 之间");
            }
        } else if ("REVERSE_PASS".equals(type)) {
            if (body.getThresholdMinutes() != null && (body.getThresholdMinutes() < 1 || body.getThresholdMinutes() > 1440)) {
                throw new BusinessException("时间窗口（分钟）应在 1~1440 之间");
            }
        } else if ("OFF_HOURS".equals(type)) {
            if (!validTime(body.getStartTime()) || !validTime(body.getEndTime())) {
                throw new BusinessException("非工作时段格式应为 HH:mm");
            }
            if (Objects.equals(body.getStartTime(), body.getEndTime())) {
                throw new BusinessException("开始时间与结束时间不能相同");
            }
        }
        if (body.getPointIds() != null && !body.getPointIds().trim().isEmpty()) {
            for (String s : body.getPointIds().split(",")) {
                String v = s.trim();
                if (v.isEmpty()) {
                    continue;
                }
                try {
                    Long pid = Long.valueOf(v);
                    if (pointMapper.selectById(pid) == null) {
                        throw new BusinessException("适用点位不存在：ID=" + pid);
                    }
                } catch (NumberFormatException e) {
                    throw new BusinessException("适用点位参数格式错误");
                }
            }
        }
    }

    private static boolean validTime(String t) {
        return t != null && t.matches("^([01]\\d|2[0-3]):[0-5]\\d$");
    }

    private static String normalizePoints(String ids) {
        if (ids == null || ids.trim().isEmpty()) {
            return "";
        }
        List<String> list = new ArrayList<>();
        for (String s : ids.split(",")) {
            String v = s.trim();
            if (!v.isEmpty() && !list.contains(v)) {
                list.add(v);
            }
        }
        return String.join(",", list);
    }

    // ==================== 异常记录与处置 ====================

    @GetMapping("/anomalies")
    @RequirePerm("anomaly:view")
    public Result<PageResult<Map<String, Object>>> anomalies(@RequestParam(defaultValue = "1") long page,
                                                            @RequestParam(defaultValue = "10") long size,
                                                            @RequestParam(required = false) String ruleType,
                                                            @RequestParam(required = false) String status,
                                                            @RequestParam(required = false) Long pointId,
                                                            @RequestParam(required = false) String level,
                                                            @RequestParam(required = false) String startTime,
                                                            @RequestParam(required = false) String endTime,
                                                            @RequestParam(required = false) String keyword) {
        UserSession session = accessGuard.current();
        LambdaQueryWrapper<AnomalyRecord> w = new LambdaQueryWrapper<>();
        if (ruleType != null && !ruleType.isEmpty()) {
            String code = dictService.resolve("anomaly_type", ruleType);
            w.eq(AnomalyRecord::getRuleType, code == null ? ruleType : code);
        }
        if (status != null && !status.isEmpty()) {
            if (!"PENDING".equals(status) && !"HANDLED".equals(status)) {
                throw new BusinessException("异常状态不合法");
            }
            w.eq(AnomalyRecord::getStatus, status);
        }
        if (pointId != null) {
            w.eq(AnomalyRecord::getPointId, pointId);
        }
        if (level != null && !level.isEmpty()) {
            w.eq(AnomalyRecord::getLevel, level);
        }
        LocalDateTime start = TimeUtil.parseDateTime(startTime);
        LocalDateTime end = TimeUtil.parseDateTimeEnd(endTime);
        if (start != null) {
            w.ge(AnomalyRecord::getOccurTime, start);
        }
        if (end != null) {
            w.le(AnomalyRecord::getOccurTime, end);
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            String k = keyword.trim();
            w.and(q -> q.like(AnomalyRecord::getAnomalyNo, k).or().like(AnomalyRecord::getPersonName, k));
        }
        if (!session.isAllScope()) {
            if (session.getDeptId() == null) {
                return Result.ok(new PageResult<>(new ArrayList<>(), 0, page, size));
            }
            w.eq(AnomalyRecord::getDeptId, session.getDeptId());
        }
        w.orderByDesc(AnomalyRecord::getOccurTime).orderByDesc(AnomalyRecord::getId);
        Page<AnomalyRecord> p = anomalyMapper.selectPage(new Page<>(page, Math.min(size, 100)), w);
        Map<Long, AnomalyRule> ruleMap = new HashMap<>();
        for (AnomalyRule r : ruleMapper.selectList(null)) {
            ruleMap.put(r.getId(), r);
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (AnomalyRecord a : p.getRecords()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", a.getId());
            m.put("anomalyNo", a.getAnomalyNo());
            m.put("ruleId", a.getRuleId());
            m.put("ruleType", a.getRuleType());
            AnomalyRule rule = ruleMap.get(a.getRuleId());
            m.put("ruleName", rule == null ? a.getRuleType() : rule.getRuleName());
            m.put("recordId", a.getRecordId());
            m.put("eventId", a.getEventId());
            m.put("personId", a.getPersonId());
            m.put("personName", a.getPersonName());
            m.put("deptId", a.getDeptId());
            m.put("pointId", a.getPointId());
            m.put("pointName", a.getPointName());
            m.put("occurTime", a.getOccurTime());
            m.put("level", a.getLevel());
            m.put("status", a.getStatus());
            m.put("handleType", a.getHandleType());
            m.put("handleOpinion", a.getHandleOpinion());
            m.put("handleUserName", a.getHandleUserName());
            m.put("handleTime", a.getHandleTime());
            m.put("createdAt", a.getCreatedAt());
            list.add(m);
        }
        return Result.ok(new PageResult<>(list, p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @GetMapping("/anomalies/{id}")
    @RequirePerm("anomaly:view")
    public Result<Map<String, Object>> anomalyDetail(@PathVariable Long id) {
        AnomalyRecord a = anomalyMapper.selectById(id);
        if (a == null) {
            throw new BusinessException(404, "异常记录不存在");
        }
        UserSession session = accessGuard.current();
        if (!session.isAllScope()) {
            accessGuard.requireDeptAccess(a.getDeptId(), "查看异常记录(ID=" + id + ")");
        }
        AnomalyRule rule = ruleMapper.selectById(a.getRuleId());
        RecordVO record = null;
        if (a.getRecordId() != null) {
            record = recordMapper.selectRecordDetail(a.getRecordId());
            if (record != null) {
                accessGuard.maskRecord(record);
            }
        }
        List<AnomalyHandleLog> logs = handleLogMapper.selectList(new LambdaQueryWrapper<AnomalyHandleLog>()
                .eq(AnomalyHandleLog::getAnomalyId, id).orderByAsc(AnomalyHandleLog::getCreatedAt));
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("anomaly", a);
        res.put("rule", rule);
        res.put("record", record);
        res.put("handleLogs", logs);
        return Result.ok(res);
    }

    @PostMapping("/anomalies/{id}/handle")
    @RequirePerm("anomaly:handle")
    public Result<Void> handle(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        AnomalyRecord a = anomalyMapper.selectById(id);
        if (a == null) {
            throw new BusinessException(404, "异常记录不存在");
        }
        UserSession session = accessGuard.current();
        if (!session.isAllScope()) {
            accessGuard.requireDeptAccess(a.getDeptId(), "处置异常记录(ID=" + id + ")");
        }
        String handleType = dictService.resolve("handle_type", str(body.get("handleType")));
        if (handleType == null) {
            throw new BusinessException("请选择有效的处置方式");
        }
        String opinion = str(body.get("opinion"));
        if (opinion == null) {
            throw new BusinessException("处置意见必填");
        }
        String changeReason = str(body.get("changeReason"));
        boolean rehandle = "HANDLED".equals(a.getStatus());
        if (rehandle && changeReason == null) {
            throw new BusinessException("已处理记录再次处置须填写变更原因");
        }
        LocalDateTime now = LocalDateTime.now();
        AnomalyRecord upd = new AnomalyRecord();
        upd.setId(id);
        upd.setStatus("HANDLED");
        upd.setHandleType(handleType);
        upd.setHandleOpinion(opinion.length() > 480 ? opinion.substring(0, 480) : opinion);
        upd.setHandleUserId(session.getUserId());
        upd.setHandleUserName(session.getRealName());
        upd.setHandleTime(now);
        if (rehandle) {
            upd.setChangeReason(changeReason.length() > 480 ? changeReason.substring(0, 480) : changeReason);
        }
        anomalyMapper.updateById(upd);

        AnomalyHandleLog log = new AnomalyHandleLog();
        log.setAnomalyId(id);
        log.setAction(rehandle ? "REHANDLE" : "HANDLE");
        log.setHandleType(handleType);
        log.setOpinion(opinion);
        log.setChangeReason(changeReason);
        log.setOperatorId(session.getUserId());
        log.setOperatorName(session.getRealName());
        handleLogMapper.insert(log);

        operationLogService.log("ANOMALY_HANDLE", "异常处置",
                (rehandle ? "再次处置" : "处置") + "异常 " + a.getAnomalyNo() + "，方式=" + dictService.name("handle_type", handleType)
                        + "，意见=" + opinion + (rehandle ? "，变更原因=" + changeReason : ""));
        return Result.ok();
    }

    // ==================== 关注名单 ====================

    @GetMapping("/watchlist")
    @RequirePerm("anomaly:watch")
    public Result<PageResult<WatchList>> watchList(@RequestParam(defaultValue = "1") long page,
                                                   @RequestParam(defaultValue = "10") long size,
                                                   @RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) String status) {
        expireWatchList();
        LambdaQueryWrapper<WatchList> w = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.trim().isEmpty()) {
            String k = keyword.trim();
            w.and(q -> q.like(WatchList::getPersonName, k).or().like(WatchList::getPersonNo, k).or().like(WatchList::getReason, k));
        }
        if (status != null && !status.isEmpty()) {
            w.eq(WatchList::getStatus, status);
        }
        w.orderByDesc(WatchList::getCreatedAt).orderByDesc(WatchList::getId);
        Page<WatchList> p = watchListMapper.selectPage(new Page<>(Math.max(1, page), Math.min(Math.max(1, size), 100)), w);
        Map<Long, SysDepartment> deptMap = new HashMap<>();
        for (SysDepartment d : deptMapper.selectList(null)) {
            deptMap.put(d.getId(), d);
        }
        for (WatchList item : p.getRecords()) {
            SysDepartment d = item.getDeptId() == null ? null : deptMap.get(item.getDeptId());
            item.setDeptName(d == null ? null : d.getDeptName());
        }
        return Result.ok(new PageResult<>(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @PostMapping("/watchlist")
    @RequirePerm("anomaly:watch")
    public Result<Void> addWatch(@RequestBody Map<String, Object> body) {
        Long personId = body.get("personId") == null ? null : Long.valueOf(String.valueOf(body.get("personId")));
        if (personId == null) {
            throw new BusinessException("请选择关注人员");
        }
        Person person = personMapper.selectById(personId);
        if (person == null) {
            throw new BusinessException("人员不存在");
        }
        String reason = str(body.get("reason"));
        if (reason == null) {
            throw new BusinessException("关注原因必填");
        }
        LocalDateTime validFrom = TimeUtil.parseDateTime(str(body.get("validFrom")));
        LocalDateTime validTo = TimeUtil.parseDateTime(str(body.get("validTo")));
        if (validFrom == null) {
            throw new BusinessException("生效时间必填");
        }
        if (validTo != null && !validTo.isAfter(validFrom)) {
            throw new BusinessException("失效时间必须晚于生效时间");
        }
        checkOverlap(personId, validFrom, validTo, null);
        WatchList w = new WatchList();
        w.setPersonId(personId);
        w.setPersonName(person.getName());
        w.setPersonNo(person.getStudentNo() != null ? person.getStudentNo()
                : (person.getStaffNo() != null ? person.getStaffNo() : person.getIdCard()));
        w.setDeptId(person.getDeptId());
        w.setReason(reason.length() > 240 ? reason.substring(0, 240) : reason);
        w.setValidFrom(validFrom);
        w.setValidTo(validTo);
        w.setStatus("ACTIVE");
        w.setRemark(str(body.get("remark")));
        w.setCreatedBy(accessGuard.current().getUsername());
        watchListMapper.insert(w);
        operationLogService.log("WATCH_CHANGE", "关注名单",
                "新增关注名单：人员 " + person.getName() + "(" + personId + ")，原因=" + reason
                        + "，有效期=" + TimeUtil.format(validFrom) + "~" + (validTo == null ? "长期" : TimeUtil.format(validTo)));
        return Result.ok();
    }

    @PutMapping("/watchlist/{id}")
    @RequirePerm("anomaly:watch")
    public Result<Void> updateWatch(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        WatchList old = watchListMapper.selectById(id);
        if (old == null) {
            throw new BusinessException(404, "关注名单条目不存在");
        }
        if (!"ACTIVE".equals(old.getStatus())) {
            throw new BusinessException("仅生效中的名单可修改");
        }
        String reason = str(body.get("reason"));
        if (reason == null) {
            throw new BusinessException("关注原因必填");
        }
        LocalDateTime validFrom = TimeUtil.parseDateTime(str(body.get("validFrom")));
        LocalDateTime validTo = TimeUtil.parseDateTime(str(body.get("validTo")));
        if (validFrom == null) {
            validFrom = old.getValidFrom();
        }
        if (validTo != null && !validTo.isAfter(validFrom)) {
            throw new BusinessException("失效时间必须晚于生效时间");
        }
        checkOverlap(old.getPersonId(), validFrom, validTo, id);
        LambdaUpdateWrapper<WatchList> uw = new LambdaUpdateWrapper<WatchList>()
                .eq(WatchList::getId, id)
                .set(WatchList::getReason, reason.length() > 240 ? reason.substring(0, 240) : reason)
                .set(WatchList::getValidFrom, validFrom)
                .set(WatchList::getValidTo, validTo)
                .set(WatchList::getRemark, str(body.get("remark")));
        watchListMapper.update(null, uw);
        operationLogService.log("WATCH_CHANGE", "关注名单", "修改关注名单 ID=" + id + "（人员 " + old.getPersonName() + "）");
        return Result.ok();
    }

    @PutMapping("/watchlist/{id}/revoke")
    @RequirePerm("anomaly:watch")
    public Result<Void> revokeWatch(@PathVariable Long id) {
        WatchList old = watchListMapper.selectById(id);
        if (old == null) {
            throw new BusinessException(404, "关注名单条目不存在");
        }
        if (!"ACTIVE".equals(old.getStatus())) {
            throw new BusinessException("仅生效中的名单可解除");
        }
        WatchList upd = new WatchList();
        upd.setId(id);
        upd.setStatus("REVOKED");
        watchListMapper.updateById(upd);
        operationLogService.log("WATCH_CHANGE", "关注名单", "解除关注名单 ID=" + id + "（人员 " + old.getPersonName() + "）");
        return Result.ok();
    }

    private void checkOverlap(Long personId, LocalDateTime from, LocalDateTime to, Long excludeId) {
        LambdaQueryWrapper<WatchList> w = new LambdaQueryWrapper<WatchList>()
                .eq(WatchList::getPersonId, personId).eq(WatchList::getStatus, "ACTIVE");
        if (excludeId != null) {
            w.ne(WatchList::getId, excludeId);
        }
        List<WatchList> list = watchListMapper.selectList(w);
        for (WatchList existing : list) {
            boolean fromBeforeExistingEnd = existing.getValidTo() == null || from.isBefore(existing.getValidTo());
            boolean toAfterExistingStart = to == null || to.isAfter(existing.getValidFrom());
            if (fromBeforeExistingEnd && toAfterExistingStart) {
                throw new BusinessException(409, "该人员在有效期内已列入关注名单，不能重复列入");
            }
        }
    }

    private void expireWatchList() {
        LambdaUpdateWrapper<WatchList> uw = new LambdaUpdateWrapper<WatchList>()
                .eq(WatchList::getStatus, "ACTIVE")
                .isNotNull(WatchList::getValidTo)
                .lt(WatchList::getValidTo, LocalDateTime.now())
                .set(WatchList::getStatus, "EXPIRED");
        watchListMapper.update(null, uw);
    }

    private static String str(Object o) {
        if (o == null) {
            return null;
        }
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? null : s;
    }
}
