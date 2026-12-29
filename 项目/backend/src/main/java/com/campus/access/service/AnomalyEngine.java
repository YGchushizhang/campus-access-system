package com.campus.access.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.access.entity.AccessPoint;
import com.campus.access.entity.AnomalyRecord;
import com.campus.access.entity.AnomalyRule;
import com.campus.access.entity.PassRecord;
import com.campus.access.entity.WatchList;
import com.campus.access.mapper.AccessPointMapper;
import com.campus.access.mapper.AnomalyRecordMapper;
import com.campus.access.mapper.AnomalyRuleMapper;
import com.campus.access.mapper.PassRecordMapper;
import com.campus.access.mapper.WatchListMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalTime;
import java.util.List;
import java.util.UUID;

/**
 * 异常识别规则引擎：对新增通行记录逐条匹配已启用规则，命中后生成异常记录（同一事件同一规则不重复）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnomalyEngine {

    private final AnomalyRuleMapper ruleMapper;
    private final AnomalyRecordMapper anomalyMapper;
    private final PassRecordMapper passRecordMapper;
    private final WatchListMapper watchListMapper;
    private final AccessPointMapper pointMapper;

    public void evaluate(PassRecord record) {
        if (record == null || record.getId() == null || record.getPassTime() == null) {
            return;
        }
        List<AnomalyRule> rules = ruleMapper.selectList(new LambdaQueryWrapper<AnomalyRule>()
                .eq(AnomalyRule::getEnabled, 1).orderByAsc(AnomalyRule::getPriority).orderByAsc(AnomalyRule::getId));
        for (AnomalyRule rule : rules) {
            try {
                if (matches(record, rule)) {
                    createAnomaly(record, rule);
                }
            } catch (Exception e) {
                log.warn("规则评估失败 rule={} record={}: {}", rule.getRuleCode(), record.getId(), e.getMessage());
            }
        }
    }

    private boolean matches(PassRecord r, AnomalyRule rule) {
        if (!applicablePoint(rule, r.getPointId())) {
            return false;
        }
        String type = rule.getRuleType();
        if ("NO_PERMISSION".equals(type)) {
            return "FAIL".equals(r.getPassResult()) && "NO_PERMISSION".equals(r.getFailReason());
        }
        if ("OFF_HOURS".equals(type)) {
            return inOffHours(r, rule);
        }
        if ("MULTI_FAIL".equals(type)) {
            if (r.getPersonId() == null || !"FAIL".equals(r.getPassResult())) {
                return false;
            }
            int minutes = rule.getThresholdMinutes() == null ? 5 : rule.getThresholdMinutes();
            int count = rule.getThresholdCount() == null ? 3 : rule.getThresholdCount();
            int hit = passRecordMapper.countFailInWindow(r.getPersonId(), r.getPassTime().minusMinutes(minutes), r.getPassTime());
            return hit >= count;
        }
        if ("REVERSE_PASS".equals(type)) {
            if (r.getPersonId() == null || r.getPointId() == null) {
                return false;
            }
            PassRecord prev = passRecordMapper.selectLastByPersonPoint(r.getPersonId(), r.getPointId(), r.getPassTime(), r.getId());
            if (prev == null || !java.util.Objects.equals(prev.getDirection(), r.getDirection())) {
                return false;
            }
            if (rule.getThresholdMinutes() != null && rule.getThresholdMinutes() > 0) {
                long diff = Math.abs(Duration.between(prev.getPassTime(), r.getPassTime()).toMinutes());
                return diff <= rule.getThresholdMinutes();
            }
            return true;
        }
        if ("BLACKLIST".equals(type)) {
            if (r.getPersonId() == null) {
                return false;
            }
            Long cnt = watchListMapper.selectCount(new LambdaQueryWrapper<WatchList>()
                    .eq(WatchList::getPersonId, r.getPersonId())
                    .eq(WatchList::getStatus, "ACTIVE")
                    .le(WatchList::getValidFrom, r.getPassTime())
                    .and(w -> w.isNull(WatchList::getValidTo).or().ge(WatchList::getValidTo, r.getPassTime())));
            return cnt > 0;
        }
        if ("STRANGER".equals(type)) {
            return r.getPersonId() == null;
        }
        return false;
    }

    private boolean inOffHours(PassRecord r, AnomalyRule rule) {
        LocalTime start;
        LocalTime end;
        try {
            start = LocalTime.parse(rule.getStartTime() == null ? "22:00" : rule.getStartTime());
            end = LocalTime.parse(rule.getEndTime() == null ? "06:00" : rule.getEndTime());
        } catch (Exception e) {
            return false;
        }
        LocalTime t = r.getPassTime().toLocalTime();
        if (start.isBefore(end)) {
            return !t.isBefore(start) && t.isBefore(end);
        }
        return !t.isBefore(start) || t.isBefore(end);
    }

    private boolean applicablePoint(AnomalyRule rule, Long pointId) {
        String ids = rule.getPointIds();
        if (ids == null || ids.trim().isEmpty()) {
            return true;
        }
        for (String s : ids.split(",")) {
            String v = s.trim();
            if (!v.isEmpty() && pointId != null && v.equals(String.valueOf(pointId))) {
                return true;
            }
        }
        return false;
    }

    private void createAnomaly(PassRecord r, AnomalyRule rule) {
        Long exists = anomalyMapper.selectCount(new LambdaQueryWrapper<AnomalyRecord>()
                .eq(AnomalyRecord::getRecordId, r.getId())
                .eq(AnomalyRecord::getRuleId, rule.getId()));
        if (exists > 0) {
            return;
        }
        AnomalyRecord a = new AnomalyRecord();
        a.setAnomalyNo("AN" + r.getPassTime().format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"))
                + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase());
        a.setRuleId(rule.getId());
        a.setRuleType(rule.getRuleType());
        a.setRecordId(r.getId());
        a.setEventId(r.getEventId());
        a.setPersonId(r.getPersonId());
        a.setPersonName(r.getPersonName());
        a.setDeptId(r.getDeptId());
        a.setPointId(r.getPointId());
        if (r.getPointId() != null) {
            AccessPoint p = pointMapper.selectById(r.getPointId());
            a.setPointName(p == null ? null : p.getPointName());
        }
        a.setOccurTime(r.getPassTime());
        a.setLevel(levelOf(rule.getRuleType()));
        a.setStatus("PENDING");
        try {
            anomalyMapper.insert(a);
        } catch (DuplicateKeyException ignored) {
            // 同一事件同一规则并发命中时忽略重复
        }
    }

    private String levelOf(String type) {
        if ("NO_PERMISSION".equals(type) || "MULTI_FAIL".equals(type) || "BLACKLIST".equals(type)) {
            return "HIGH";
        }
        return "MEDIUM";
    }
}
