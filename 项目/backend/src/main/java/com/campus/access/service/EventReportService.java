package com.campus.access.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.campus.access.common.BusinessException;
import com.campus.access.common.TimeUtil;
import com.campus.access.entity.AccessDevice;
import com.campus.access.entity.AccessPoint;
import com.campus.access.entity.Building;
import com.campus.access.entity.PassRecord;
import com.campus.access.entity.Person;
import com.campus.access.entity.RejectLog;
import com.campus.access.mapper.AccessDeviceMapper;
import com.campus.access.mapper.AccessPointMapper;
import com.campus.access.mapper.BuildingMapper;
import com.campus.access.mapper.PassRecordMapper;
import com.campus.access.mapper.RejectLogMapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 通行事件实时上报 / 批量补传（FR-08、FR-10）：凭证校验、幂等去重、人员匹配、规则评估。
 */
@Service
@RequiredArgsConstructor
public class EventReportService {

    private final AccessDeviceMapper deviceMapper;
    private final AccessPointMapper pointMapper;
    private final BuildingMapper buildingMapper;
    private final PassRecordMapper recordMapper;
    private final RejectLogMapper rejectLogMapper;
    private final PersonService personService;
    private final DictService dictService;
    private final AnomalyEngine anomalyEngine;
    private final ParamService paramService;
    private final ObjectMapper objectMapper;

    public Map<String, Object> reportSingle(Map<String, Object> body, String credentialHeader) {
        String deviceCode = str(body.get("deviceCode"));
        String eventId = str(body.get("eventId"));
        if (deviceCode == null || deviceCode.isEmpty()) {
            reject(deviceCode, eventId, "字段缺失：deviceCode", body);
            throw new BusinessException(4004, "字段缺失：deviceCode");
        }
        AccessDevice device = deviceMapper.selectOne(new LambdaQueryWrapper<AccessDevice>().eq(AccessDevice::getDeviceCode, deviceCode));
        if (device == null) {
            reject(deviceCode, eventId, "设备未登记", body);
            throw new BusinessException(4001, "设备未登记：" + deviceCode);
        }
        String credential = credentialHeader != null && !credentialHeader.isEmpty()
                ? credentialHeader : str(body.get("credential"));
        if (credential == null || !credential.equals(device.getCredential())) {
            reject(deviceCode, eventId, "设备凭证无效", body);
            throw new BusinessException(4002, "设备凭证无效");
        }
        if (device.getStatus() == null || device.getStatus() != 1) {
            reject(deviceCode, eventId, "设备已停用", body);
            throw new BusinessException(4003, "设备已停用：" + deviceCode);
        }

        String source = "REPLAY".equals(str(body.get("source"))) ? "REPLAY" : "REALTIME";
        Validated v = validateEvent(body, device);
        if (v.error != null) {
            reject(deviceCode, eventId, v.error, body);
            throw new BusinessException(4004, v.error);
        }
        // 幂等去重
        PassRecord existing = recordMapper.selectOne(new LambdaQueryWrapper<PassRecord>().eq(PassRecord::getEventId, v.record.getEventId()));
        if (existing != null) {
            touchDevice(device.getId());
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("duplicate", true);
            res.put("recordId", existing.getId());
            res.put("eventId", existing.getEventId());
            res.put("status", existing.getStatus());
            return res;
        }
        Person person = personService.matchByKey(str(body.get("personKey")), v.record.getPassTime());
        fillPerson(v.record, person);
        v.record.setSource(source);
        try {
            recordMapper.insert(v.record);
        } catch (DuplicateKeyException e) {
            PassRecord dup = recordMapper.selectOne(new LambdaQueryWrapper<PassRecord>().eq(PassRecord::getEventId, v.record.getEventId()));
            touchDevice(device.getId());
            Map<String, Object> res = new LinkedHashMap<>();
            res.put("duplicate", true);
            res.put("recordId", dup == null ? null : dup.getId());
            res.put("eventId", v.record.getEventId());
            return res;
        }
        touchDevice(device.getId());
        anomalyEngine.evaluate(v.record);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("duplicate", false);
        res.put("recordId", v.record.getId());
        res.put("eventId", v.record.getEventId());
        res.put("matched", person != null);
        res.put("status", v.record.getStatus());
        return res;
    }

    @Transactional
    public Map<String, Object> reportBatch(Map<String, Object> body, String credentialHeader) {
        String deviceCode = str(body.get("deviceCode"));
        Object eventsObj = body.get("events");
        if (!(eventsObj instanceof List<?> events) || events.isEmpty()) {
            throw new BusinessException(4004, "events 不能为空");
        }
        int max = paramService.getInt("batch_report_max", 10000);
        if (events.size() > max) {
            throw new BusinessException(4005, "单次批量上报超过上限 " + max + " 条");
        }
        if (deviceCode == null || deviceCode.isEmpty()) {
            // 可从凭证反查设备
            String cred = credentialHeader != null && !credentialHeader.isEmpty() ? credentialHeader : str(body.get("credential"));
            if (cred != null && !cred.isEmpty()) {
                AccessDevice d = deviceMapper.selectOne(new LambdaQueryWrapper<AccessDevice>().eq(AccessDevice::getCredential, cred));
                if (d != null) {
                    deviceCode = d.getDeviceCode();
                }
            }
        }
        AccessDevice device = deviceCode == null ? null : deviceMapper.selectOne(new LambdaQueryWrapper<AccessDevice>().eq(AccessDevice::getDeviceCode, deviceCode));
        if (device == null) {
            reject(deviceCode, null, "设备未登记（批量上报）", Map.of("count", events.size()));
            throw new BusinessException(4001, "设备未登记");
        }
        String credential = credentialHeader != null && !credentialHeader.isEmpty()
                ? credentialHeader : str(body.get("credential"));
        if (credential == null || !credential.equals(device.getCredential())) {
            reject(device.getDeviceCode(), null, "设备凭证无效（批量上报）", Map.of("count", events.size()));
            throw new BusinessException(4002, "设备凭证无效");
        }
        if (device.getStatus() == null || device.getStatus() != 1) {
            reject(device.getDeviceCode(), null, "设备已停用（批量上报）", Map.of("count", events.size()));
            throw new BusinessException(4003, "设备已停用：" + device.getDeviceCode());
        }

        int failed = 0;
        List<String> errorSamples = new ArrayList<>();
        List<Map<String, Object>> validMaps = new ArrayList<>();
        for (Object o : events) {
            if (!(o instanceof Map<?, ?> m)) {
                failed++;
                continue;
            }
            @SuppressWarnings("unchecked")
            Map<String, Object> em = (Map<String, Object>) m;
            String evDevice = str(em.get("deviceCode"));
            if (evDevice != null && !evDevice.isEmpty() && !evDevice.equals(device.getDeviceCode())) {
                failed++;
                if (errorSamples.size() < 20) {
                    errorSamples.add("事件 " + str(em.get("eventId")) + " 设备编号与凭证设备不一致");
                }
                continue;
            }
            em.putIfAbsent("deviceCode", device.getDeviceCode());
            validMaps.add(em);
        }

        // 预查询已存在事件号
        List<String> eventIds = new ArrayList<>();
        for (Map<String, Object> em : validMaps) {
            String ev = str(em.get("eventId"));
            if (ev != null && !ev.isEmpty() && ev.length() <= 64) {
                eventIds.add(ev);
            }
        }
        Set<String> existing = new HashSet<>();
        for (int i = 0; i < eventIds.size(); i += 500) {
            List<String> chunk = eventIds.subList(i, Math.min(eventIds.size(), i + 500));
            List<PassRecord> list = recordMapper.selectList(new LambdaQueryWrapper<PassRecord>()
                    .select(PassRecord::getEventId).in(PassRecord::getEventId, chunk));
            for (PassRecord r : list) {
                existing.add(r.getEventId());
            }
        }

        Set<String> seenInBatch = new HashSet<>();
        Map<String, Person> personCache = new HashMap<>();
        int inserted = 0;
        int duplicates = 0;
        List<PassRecord> insertedRecords = new ArrayList<>();
        for (Map<String, Object> em : validMaps) {
            String eventId = str(em.get("eventId"));
            if (eventId != null && (existing.contains(eventId) || !seenInBatch.add(eventId))) {
                duplicates++;
                continue;
            }
            Validated v = validateEvent(em, device);
            if (v.error != null) {
                failed++;
                if (errorSamples.size() < 20) {
                    errorSamples.add("事件 " + eventId + "：" + v.error);
                }
                if (errorSamples.size() <= 5) {
                    reject(device.getDeviceCode(), eventId, v.error, em);
                }
                continue;
            }
            String pk = str(em.get("personKey"));
            String cacheKey = pk == null ? null : pk + "|" + v.record.getPassTime().toLocalDate();
            Person person;
            if (cacheKey != null && personCache.containsKey(cacheKey)) {
                person = personCache.get(cacheKey);
            } else {
                person = personService.matchByKey(pk, v.record.getPassTime());
                if (cacheKey != null) {
                    personCache.put(cacheKey, person);
                }
            }
            fillPerson(v.record, person);
            v.record.setSource("REPLAY");
            try {
                recordMapper.insert(v.record);
                inserted++;
                insertedRecords.add(v.record);
            } catch (DuplicateKeyException e) {
                duplicates++;
            }
        }
        touchDevice(device.getId());
        // 规则评估（陌生人员、非工作时段等；异常生成失败不影响上报结果）
        for (PassRecord r : insertedRecords) {
            try {
                anomalyEngine.evaluate(r);
            } catch (Exception ignored) {
            }
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("received", events.size());
        res.put("inserted", inserted);
        res.put("duplicates", duplicates);
        res.put("failed", failed);
        res.put("errorSamples", errorSamples);
        return res;
    }

    private static class Validated {
        PassRecord record;
        String error;
    }

    private Validated validateEvent(Map<String, Object> em, AccessDevice device) {
        Validated v = new Validated();
        List<String> errs = new ArrayList<>();
        String eventId = str(em.get("eventId"));
        String personKey = str(em.get("personKey"));
        String passTimeStr = str(em.get("passTime"));
        String directionRaw = str(em.get("direction"));
        String modeRaw = str(em.get("passMode"));
        String resultRaw = str(em.get("passResult"));
        String failRaw = str(em.get("failReason"));
        String snapshot = str(em.get("snapshotUrl"));
        if (eventId == null || eventId.isEmpty()) {
            errs.add("eventId 缺失");
        } else if (eventId.length() > 64) {
            errs.add("eventId 超长");
        }
        if (personKey == null || personKey.isEmpty()) {
            errs.add("personKey 缺失");
        } else if (personKey.length() > 64) {
            errs.add("personKey 超长");
        }
        LocalDateTime passTime = null;
        if (passTimeStr == null || passTimeStr.isEmpty()) {
            errs.add("passTime 缺失");
        } else {
            try {
                passTime = TimeUtil.parseDateTime(passTimeStr);
            } catch (Exception e) {
                errs.add("passTime 格式错误");
            }
        }
        String direction = dictService.resolve("direction", directionRaw);
        if (direction == null) {
            errs.add("direction 不合法");
        }
        String mode = dictService.resolve("pass_mode", modeRaw);
        if (mode == null) {
            errs.add("passMode 不合法");
        }
        String result = dictService.resolve("pass_result", resultRaw);
        if (result == null) {
            errs.add("passResult 不合法");
        }
        String failReason = null;
        if ("FAIL".equals(result) && failRaw != null && !failRaw.isEmpty()) {
            failReason = dictService.resolve("fail_reason", failRaw);
        }
        if (snapshot != null && snapshot.length() > 250) {
            errs.add("snapshotUrl 超长");
        }
        if (!errs.isEmpty()) {
            v.error = String.join("；", errs);
            return v;
        }
        AccessPoint point = pointMapper.selectById(device.getPointId());
        Building building = point == null ? null : buildingMapper.selectById(point.getBuildingId());
        if (point == null || building == null) {
            v.error = "设备所属点位配置异常";
            return v;
        }
        PassRecord pr = new PassRecord();
        pr.setEventId(eventId);
        pr.setDeviceId(device.getId());
        pr.setDeviceCode(device.getDeviceCode());
        pr.setPointId(device.getPointId());
        pr.setBuildingId(building.getId());
        pr.setCampusId(building.getCampusId());
        pr.setPersonKey(personKey);
        pr.setPassTime(passTime);
        pr.setDirection(direction);
        pr.setPassMode(mode);
        pr.setPassResult(result);
        pr.setFailReason("FAIL".equals(result) ? failReason : null);
        pr.setSnapshotUrl(snapshot == null || snapshot.isEmpty() ? null : snapshot);
        v.record = pr;
        return v;
    }

    private void fillPerson(PassRecord pr, Person person) {
        if (person == null) {
            pr.setPersonId(null);
            pr.setPersonName(null);
            pr.setDeptId(null);
            pr.setStatus("PENDING_CLAIM");
        } else {
            pr.setPersonId(person.getId());
            pr.setPersonName(person.getName());
            pr.setDeptId(person.getDeptId());
            pr.setStatus("NORMAL");
        }
    }

    private void touchDevice(Long deviceId) {
        LambdaUpdateWrapper<AccessDevice> uw = new LambdaUpdateWrapper<AccessDevice>()
                .eq(AccessDevice::getId, deviceId).set(AccessDevice::getLastReportTime, LocalDateTime.now());
        deviceMapper.update(null, uw);
    }

    private void reject(String deviceCode, String eventId, String reason, Object raw) {
        try {
            RejectLog log = new RejectLog();
            log.setDeviceCode(deviceCode);
            log.setEventId(eventId);
            log.setReason(reason.length() > 250 ? reason.substring(0, 250) : reason);
            String json = objectMapper.writeValueAsString(raw);
            log.setRawPayload(json.length() > 2000 ? json.substring(0, 2000) : json);
            rejectLogMapper.insert(log);
        } catch (Exception ignored) {
        }
    }

    private static String str(Object o) {
        if (o == null) {
            return null;
        }
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? null : s;
    }
}
