package com.campus.access.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.access.common.BusinessException;
import com.campus.access.common.TimeUtil;
import com.campus.access.entity.AccessDevice;
import com.campus.access.entity.AccessPoint;
import com.campus.access.entity.Building;
import com.campus.access.entity.ImportTask;
import com.campus.access.entity.PassRecord;
import com.campus.access.entity.Person;
import com.campus.access.entity.SysDepartment;
import com.campus.access.mapper.AccessDeviceMapper;
import com.campus.access.mapper.AccessPointMapper;
import com.campus.access.mapper.BuildingMapper;
import com.campus.access.mapper.ImportTaskMapper;
import com.campus.access.mapper.PassRecordMapper;
import com.campus.access.mapper.PersonMapper;
import com.campus.access.mapper.SysDepartmentMapper;
import com.campus.access.security.AuthContext;
import com.campus.access.security.UserSession;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class ImportService {

    private static final int MAX_ERRORS = 1000;

    private final ExcelService excelService;
    private final DictService dictService;
    private final PersonService personService;
    private final PersonMapper personMapper;
    private final AccessDeviceMapper deviceMapper;
    private final AccessPointMapper pointMapper;
    private final BuildingMapper buildingMapper;
    private final SysDepartmentMapper deptMapper;
    private final PassRecordMapper passRecordMapper;
    private final ImportTaskMapper importTaskMapper;
    private final AnomalyEngine anomalyEngine;
    private final OperationLogService operationLogService;
    private final ObjectMapper objectMapper;

    private final Map<String, RecordStage> recordStages = new ConcurrentHashMap<>();
    private final Map<String, PersonStage> personStages = new ConcurrentHashMap<>();

    private static class StagedRec {
        PassRecord record;
        int row;
    }

    private static class RecordStage {
        String batchId;
        String fileName;
        int total;
        int invalidCount;
        List<StagedRec> rows = new ArrayList<>();
        List<Map<String, Object>> errors = new ArrayList<>();
        long expireAt;
    }

    private static class StagedPerson {
        Person person;
        int row;
    }

    private static class PersonStage {
        String batchId;
        String fileName;
        int total;
        int invalidCount;
        List<StagedPerson> rows = new ArrayList<>();
        List<Map<String, Object>> errors = new ArrayList<>();
        long expireAt;
    }

    // ==================== 通行记录导入 ====================

    public Map<String, Object> precheckRecords(MultipartFile file) {
        String fileName = file.getOriginalFilename() == null ? "import.xlsx" : file.getOriginalFilename();
        List<List<String>> rows;
        try {
            rows = excelService.readRows(file.getInputStream(), fileName);
        } catch (Exception e) {
            throw new BusinessException("文件读取失败：" + e.getMessage());
        }
        if (rows.isEmpty()) {
            throw new BusinessException("文件内容为空");
        }
        int start = hasHeader(rows.get(0), "事件唯一号", "eventId") ? 1 : 0;
        int dataRows = 0;
        for (int i = start; i < rows.size(); i++) {
            if (!isBlankRow(rows.get(i))) {
                dataRows++;
            }
        }
        if (dataRows == 0) {
            throw new BusinessException("文件无有效数据行");
        }
        if (dataRows > 10000) {
            throw new BusinessException("单次导入 " + dataRows + " 条，超过上限 10000 条，请分批提交");
        }

        Map<String, AccessDevice> deviceMap = new HashMap<>();
        for (AccessDevice d : deviceMapper.selectList(null)) {
            deviceMap.put(d.getDeviceCode(), d);
        }
        Map<Long, AccessPoint> pointMap = new HashMap<>();
        for (AccessPoint p : pointMapper.selectList(null)) {
            pointMap.put(p.getId(), p);
        }
        Map<Long, Building> buildingMap = new HashMap<>();
        for (Building b : buildingMapper.selectList(null)) {
            buildingMap.put(b.getId(), b);
        }

        // 预加载文件中事件号已存在的记录
        Set<String> fileEventIds = new HashSet<>();
        List<String> allEventIds = new ArrayList<>();
        for (int i = start; i < rows.size(); i++) {
            List<String> r = rows.get(i);
            if (!isBlankRow(r)) {
                String ev = col(r, 0);
                if (!ev.isEmpty() && ev.length() <= 64) {
                    allEventIds.add(ev);
                }
            }
        }
        Set<String> existingEventIds = new HashSet<>();
        for (int i = 0; i < allEventIds.size(); i += 500) {
            List<String> chunk = allEventIds.subList(i, Math.min(allEventIds.size(), i + 500));
            List<PassRecord> list = passRecordMapper.selectList(new LambdaQueryWrapper<PassRecord>()
                    .select(PassRecord::getEventId).in(PassRecord::getEventId, chunk));
            for (PassRecord pr : list) {
                existingEventIds.add(pr.getEventId());
            }
        }

        Map<String, Person> personCache = new HashMap<>();
        RecordStage stage = new RecordStage();
        stage.batchId = UUID.randomUUID().toString().replace("-", "");
        stage.fileName = fileName;
        stage.expireAt = System.currentTimeMillis() + 30 * 60_000L;

        for (int i = start; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            if (isBlankRow(row)) {
                continue;
            }
            stage.total++;
            int rowNum = i + 1;
            List<String> errs = new ArrayList<>();
            String eventId = col(row, 0);
            String deviceCode = col(row, 1);
            String personKey = col(row, 2);
            String passTimeStr = col(row, 3);
            String directionRaw = col(row, 4);
            String modeRaw = col(row, 5);
            String resultRaw = col(row, 6);
            String failRaw = col(row, 7);
            String snapshot = col(row, 8);

            if (eventId.isEmpty()) {
                errs.add("事件唯一号缺失");
            } else if (eventId.length() > 64) {
                errs.add("事件唯一号超长");
            } else if (!fileEventIds.add(eventId)) {
                errs.add("文件内事件唯一号重复");
            } else if (existingEventIds.contains(eventId)) {
                errs.add("事件唯一号已存在");
            }
            AccessDevice device = null;
            if (deviceCode.isEmpty()) {
                errs.add("设备编号缺失");
            } else {
                device = deviceMap.get(deviceCode);
                if (device == null) {
                    errs.add("设备未登记：" + deviceCode);
                } else if (device.getStatus() == null || device.getStatus() != 1) {
                    errs.add("设备已停用：" + deviceCode);
                }
            }
            LocalDateTime passTime = null;
            if (passTimeStr.isEmpty()) {
                errs.add("通行时间缺失");
            } else {
                try {
                    passTime = TimeUtil.parseDateTime(passTimeStr);
                } catch (Exception e) {
                    errs.add("通行时间格式错误");
                }
            }
            String direction = dictService.resolve("direction", directionRaw);
            if (direction == null) {
                errs.add("通行方向不合法：" + directionRaw);
            }
            String mode = dictService.resolve("pass_mode", modeRaw);
            if (mode == null) {
                errs.add("通行方式不合法：" + modeRaw);
            }
            String result = dictService.resolve("pass_result", resultRaw);
            if (result == null) {
                errs.add("通行结果不合法：" + resultRaw);
            }
            String failReason = null;
            if ("FAIL".equals(result) && !failRaw.isEmpty()) {
                failReason = dictService.resolve("fail_reason", failRaw);
                if (failReason == null) {
                    errs.add("失败原因不合法：" + failRaw);
                }
            }
            if (!snapshot.isEmpty() && snapshot.length() > 250) {
                errs.add("抓拍图片地址超长");
            }
            if (personKey.length() > 64) {
                errs.add("人员标识超长");
            }

            if (!errs.isEmpty()) {
                stage.invalidCount++;
                if (stage.errors.size() < MAX_ERRORS) {
                    Map<String, Object> e = new LinkedHashMap<>();
                    e.put("row", rowNum);
                    e.put("reason", String.join("；", errs));
                    stage.errors.add(e);
                }
                continue;
            }
            PassRecord pr = new PassRecord();
            pr.setEventId(eventId);
            pr.setDeviceId(device.getId());
            pr.setDeviceCode(device.getDeviceCode());
            pr.setPointId(device.getPointId());
            AccessPoint point = pointMap.get(device.getPointId());
            if (point == null) {
                errs.add("设备所属点位不存在");
            } else {
                pr.setBuildingId(point.getBuildingId());
                Building building = buildingMap.get(point.getBuildingId());
                if (building == null) {
                    errs.add("点位所属楼宇不存在");
                } else {
                    pr.setCampusId(building.getCampusId());
                }
            }
            if (!errs.isEmpty()) {
                stage.invalidCount++;
                if (stage.errors.size() < MAX_ERRORS) {
                    Map<String, Object> e = new LinkedHashMap<>();
                    e.put("row", rowNum);
                    e.put("reason", String.join("；", errs));
                    stage.errors.add(e);
                }
                continue;
            }
            Person person = null;
            if (!personKey.isEmpty()) {
                String cacheKey = personKey + "|" + passTime.toLocalDate();
                if (personCache.containsKey(cacheKey)) {
                    person = personCache.get(cacheKey);
                } else {
                    person = personService.matchByKey(personKey, passTime);
                    personCache.put(cacheKey, person);
                }
            }
            pr.setPersonId(person == null ? null : person.getId());
            pr.setPersonName(person == null ? null : person.getName());
            pr.setDeptId(person == null ? null : person.getDeptId());
            pr.setPersonKey(personKey.isEmpty() ? null : personKey);
            pr.setPassTime(passTime);
            pr.setDirection(direction);
            pr.setPassMode(mode);
            pr.setPassResult(result);
            pr.setFailReason("FAIL".equals(result) ? failReason : null);
            pr.setSnapshotUrl(snapshot.isEmpty() ? null : snapshot);
            pr.setStatus(person == null ? "PENDING_CLAIM" : "NORMAL");
            pr.setSource("IMPORT");
            StagedRec sr = new StagedRec();
            sr.record = pr;
            sr.row = rowNum;
            stage.rows.add(sr);
        }

        recordStages.put(stage.batchId, stage);
        cleanupStages();
        saveImportTask(stage.batchId, "RECORD", fileName, stage.total, stage.rows.size(), 0,
                stage.errors.size(), "PRECHECKED", stage.errors);
        return buildPrecheckResult(stage.batchId, fileName, stage.total, stage.rows.size(), stage.errors, stage.expireAt);
    }

    public Map<String, Object> confirmRecords(String batchId) {
        RecordStage stage = recordStages.remove(batchId);
        if (stage == null) {
            throw new BusinessException("导入批次不存在或已过期，请重新上传预校验");
        }
        if (stage.expireAt < System.currentTimeMillis()) {
            throw new BusinessException("导入批次已过期（预校验结果仅保留30分钟），请重新上传预校验");
        }
        int success = 0;
        int fail = 0;
        List<Map<String, Object>> errors = new ArrayList<>(stage.errors);
        for (StagedRec sr : stage.rows) {
            try {
                sr.record.setId(null);
                passRecordMapper.insert(sr.record);
                success++;
            } catch (DuplicateKeyException e) {
                fail++;
                if (errors.size() < MAX_ERRORS) {
                    Map<String, Object> err = new LinkedHashMap<>();
                    err.put("row", sr.row);
                    err.put("reason", "事件唯一号已存在（确认导入时冲突）");
                    errors.add(err);
                }
                continue;
            } catch (Exception e) {
                fail++;
                if (errors.size() < MAX_ERRORS) {
                    Map<String, Object> err = new LinkedHashMap<>();
                    err.put("row", sr.row);
                    err.put("reason", "写入失败：" + e.getMessage());
                    errors.add(err);
                }
                continue;
            }
            try {
                anomalyEngine.evaluate(sr.record);
            } catch (Exception ignored) {
                // 异常识别失败不影响已成功入库的记录
            }
        }
        int totalFail = stage.invalidCount + fail;
        String status = success > 0 || totalFail == 0 ? "SUCCESS" : "FAILED";
        ImportTask task = importTaskMapper.selectOne(new LambdaQueryWrapper<ImportTask>().eq(ImportTask::getBatchId, batchId));
        if (task != null) {
            task.setSuccessCount(success);
            task.setFailCount(totalFail);
            task.setStatus(status);
            task.setErrorJson(toJson(errors));
            task.setFinishedAt(LocalDateTime.now());
            importTaskMapper.updateById(task);
        }
        operationLogService.log("RECORD_IMPORT", "数据接入",
                "批量导入通行记录：文件=" + stage.fileName + "，总数=" + stage.total + "，成功=" + success + "，失败=" + totalFail);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("batchId", batchId);
        res.put("fileName", stage.fileName);
        res.put("total", stage.total);
        res.put("successCount", success);
        res.put("failCount", totalFail);
        res.put("status", status);
        res.put("errors", errors);
        return res;
    }

    // ==================== 人员导入 ====================

    public Map<String, Object> precheckPersons(MultipartFile file) {
        String fileName = file.getOriginalFilename() == null ? "persons.xlsx" : file.getOriginalFilename();
        List<List<String>> rows;
        try {
            rows = excelService.readRows(file.getInputStream(), fileName);
        } catch (Exception e) {
            throw new BusinessException("文件读取失败：" + e.getMessage());
        }
        if (rows.isEmpty()) {
            throw new BusinessException("文件内容为空");
        }
        int start = hasHeader(rows.get(0), "姓名", "name") ? 1 : 0;
        int dataRows = 0;
        for (int i = start; i < rows.size(); i++) {
            if (!isBlankRow(rows.get(i))) {
                dataRows++;
            }
        }
        if (dataRows == 0) {
            throw new BusinessException("文件无有效数据行");
        }
        if (dataRows > 10000) {
            throw new BusinessException("单次导入 " + dataRows + " 条，超过上限 10000 条，请分批提交");
        }

        Map<String, SysDepartment> deptMap = new HashMap<>();
        for (SysDepartment d : deptMapper.selectList(null)) {
            deptMap.put(d.getDeptCode(), d);
        }
        Map<String, List<LocalDate[]>> existCards = new HashMap<>();
        Map<String, List<LocalDate[]>> existStudents = new HashMap<>();
        Map<String, List<LocalDate[]>> existStaffs = new HashMap<>();
        for (Person p : personMapper.selectList(new LambdaQueryWrapper<Person>().eq(Person::getStatus, 1))) {
            if (p.getCardNo() != null) {
                addRange(existCards, p.getCardNo(), p.getValidFrom(), p.getValidTo());
            }
            if (p.getStudentNo() != null) {
                addRange(existStudents, p.getStudentNo(), p.getValidFrom(), p.getValidTo());
            }
            if (p.getStaffNo() != null) {
                addRange(existStaffs, p.getStaffNo(), p.getValidFrom(), p.getValidTo());
            }
        }
        Map<String, List<LocalDate[]>> fileCards = new HashMap<>();
        Map<String, List<LocalDate[]>> fileStudents = new HashMap<>();
        Map<String, List<LocalDate[]>> fileStaffs = new HashMap<>();

        PersonStage stage = new PersonStage();
        stage.batchId = UUID.randomUUID().toString().replace("-", "");
        stage.fileName = fileName;
        stage.expireAt = System.currentTimeMillis() + 30 * 60_000L;

        for (int i = start; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            if (isBlankRow(row)) {
                continue;
            }
            stage.total++;
            int rowNum = i + 1;
            List<String> errs = new ArrayList<>();
            String name = col(row, 0);
            String typeRaw = col(row, 1);
            String studentNo = col(row, 2);
            String staffNo = col(row, 3);
            String idCard = col(row, 4);
            String phone = col(row, 5);
            String cardNo = col(row, 6);
            String deptCode = col(row, 7);
            String validFromStr = col(row, 8);
            String validToStr = col(row, 9);

            if (name.isEmpty()) {
                errs.add("姓名缺失");
            } else if (name.length() > 32) {
                errs.add("姓名超长");
            }
            String personType = dictService.resolve("person_type", typeRaw);
            if (personType == null) {
                errs.add("人员类别不合法：" + typeRaw);
            }
            if (studentNo.isEmpty() && staffNo.isEmpty() && idCard.isEmpty()) {
                errs.add("学号、工号、证件号至少填写一个");
            }
            if (!idCard.isEmpty() && !idCard.matches("[0-9A-Za-z]{6,32}")) {
                errs.add("证件号格式不正确");
            }
            if (!phone.isEmpty() && !phone.matches("\\d{6,20}")) {
                errs.add("手机号格式不正确");
            }
            SysDepartment dept = null;
            if (!deptCode.isEmpty()) {
                dept = deptMap.get(deptCode);
                if (dept == null) {
                    errs.add("院系编码不存在：" + deptCode);
                }
            }
            LocalDate validFrom = null;
            LocalDate validTo = null;
            try {
                validFrom = validFromStr.isEmpty() ? null : LocalDate.parse(validFromStr.replace('/', '-'));
            } catch (Exception e) {
                errs.add("有效期起格式错误");
            }
            try {
                validTo = validToStr.isEmpty() ? null : LocalDate.parse(validToStr.replace('/', '-'));
            } catch (Exception e) {
                errs.add("有效期止格式错误");
            }
            if (validFrom != null && validTo != null && validFrom.isAfter(validTo)) {
                errs.add("有效期起不能晚于有效期止");
            }
            if (!cardNo.isEmpty()) {
                if (overlapAny(existCards.get(cardNo), validFrom, validTo)) {
                    errs.add("门禁卡号在有效期内已存在：" + cardNo);
                } else if (overlapAny(fileCards.get(cardNo), validFrom, validTo)) {
                    errs.add("门禁卡号在文件内有效期重叠：" + cardNo);
                } else {
                    addRange(fileCards, cardNo, validFrom, validTo);
                }
            }
            if (!studentNo.isEmpty()) {
                if (overlapAny(existStudents.get(studentNo), validFrom, validTo)) {
                    errs.add("学号在有效期内已存在：" + studentNo);
                } else if (overlapAny(fileStudents.get(studentNo), validFrom, validTo)) {
                    errs.add("学号在文件内有效期重叠：" + studentNo);
                } else {
                    addRange(fileStudents, studentNo, validFrom, validTo);
                }
            }
            if (!staffNo.isEmpty()) {
                if (overlapAny(existStaffs.get(staffNo), validFrom, validTo)) {
                    errs.add("工号在有效期内已存在：" + staffNo);
                } else if (overlapAny(fileStaffs.get(staffNo), validFrom, validTo)) {
                    errs.add("工号在文件内有效期重叠：" + staffNo);
                } else {
                    addRange(fileStaffs, staffNo, validFrom, validTo);
                }
            }
            if (!errs.isEmpty()) {
                stage.invalidCount++;
                if (stage.errors.size() < MAX_ERRORS) {
                    Map<String, Object> e = new LinkedHashMap<>();
                    e.put("row", rowNum);
                    e.put("reason", String.join("；", errs));
                    stage.errors.add(e);
                }
                continue;
            }
            Person p = new Person();
            p.setName(name);
            p.setPersonType(personType);
            p.setStudentNo(emptyToNull(studentNo));
            p.setStaffNo(emptyToNull(staffNo));
            p.setIdCard(emptyToNull(idCard));
            p.setPhone(emptyToNull(phone));
            p.setCardNo(emptyToNull(cardNo));
            p.setDeptId(dept == null ? null : dept.getId());
            p.setValidFrom(validFrom);
            p.setValidTo(validTo);
            p.setStatus(1);
            StagedPerson sp = new StagedPerson();
            sp.person = p;
            sp.row = rowNum;
            stage.rows.add(sp);
        }
        personStages.put(stage.batchId, stage);
        cleanupStages();
        saveImportTask(stage.batchId, "PERSON", fileName, stage.total, stage.rows.size(), 0,
                stage.errors.size(), "PRECHECKED", stage.errors);
        return buildPrecheckResult(stage.batchId, fileName, stage.total, stage.rows.size(), stage.errors, stage.expireAt);
    }

    public Map<String, Object> confirmPersons(String batchId) {
        PersonStage stage = personStages.remove(batchId);
        if (stage == null) {
            throw new BusinessException("导入批次不存在或已过期，请重新上传预校验");
        }
        if (stage.expireAt < System.currentTimeMillis()) {
            throw new BusinessException("导入批次已过期（预校验结果仅保留30分钟），请重新上传预校验");
        }
        int success = 0;
        int fail = 0;
        List<Map<String, Object>> errors = new ArrayList<>(stage.errors);
        for (StagedPerson sp : stage.rows) {
            String conflict = personService.findConflict(sp.person, null);
            if (conflict != null) {
                fail++;
                if (errors.size() < MAX_ERRORS) {
                    Map<String, Object> err = new LinkedHashMap<>();
                    err.put("row", sp.row);
                    err.put("reason", conflict);
                    errors.add(err);
                }
                continue;
            }
            try {
                sp.person.setId(null);
                personMapper.insert(sp.person);
                success++;
            } catch (Exception e) {
                fail++;
                if (errors.size() < MAX_ERRORS) {
                    Map<String, Object> err = new LinkedHashMap<>();
                    err.put("row", sp.row);
                    err.put("reason", "写入失败：" + e.getMessage());
                    errors.add(err);
                }
            }
        }
        int totalFail = stage.invalidCount + fail;
        String status = success > 0 || totalFail == 0 ? "SUCCESS" : "FAILED";
        ImportTask task = importTaskMapper.selectOne(new LambdaQueryWrapper<ImportTask>().eq(ImportTask::getBatchId, batchId));
        if (task != null) {
            task.setSuccessCount(success);
            task.setFailCount(totalFail);
            task.setStatus(status);
            task.setErrorJson(toJson(errors));
            task.setFinishedAt(LocalDateTime.now());
            importTaskMapper.updateById(task);
        }
        operationLogService.log("PERSON_IMPORT", "人员信息",
                "批量导入人员：文件=" + stage.fileName + "，总数=" + stage.total + "，成功=" + success + "，失败=" + totalFail);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("batchId", batchId);
        res.put("fileName", stage.fileName);
        res.put("total", stage.total);
        res.put("successCount", success);
        res.put("failCount", totalFail);
        res.put("status", status);
        res.put("errors", errors);
        return res;
    }

    // ==================== 公共方法 ====================

    private void cleanupStages() {
        long now = System.currentTimeMillis();
        recordStages.entrySet().removeIf(e -> e.getValue().expireAt < now);
        personStages.entrySet().removeIf(e -> e.getValue().expireAt < now);
    }

    private void saveImportTask(String batchId, String type, String fileName, int total, int valid, int success,
                                int fail, String status, List<Map<String, Object>> errors) {
        ImportTask t = new ImportTask();
        t.setBatchId(batchId);
        t.setTaskType(type);
        t.setFileName(fileName);
        t.setTotalCount(total);
        t.setValidCount(valid);
        t.setSuccessCount(success);
        t.setFailCount(fail);
        t.setStatus(status);
        t.setErrorJson(toJson(errors));
        UserSession s = AuthContext.get();
        if (s != null) {
            t.setOperatorId(s.getUserId());
            t.setOperatorName(s.getUsername());
        }
        importTaskMapper.insert(t);
    }

    public List<ImportTask> importTasks(String taskType, int limit) {
        LambdaQueryWrapper<ImportTask> w = new LambdaQueryWrapper<>();
        if (taskType != null && !taskType.isEmpty()) {
            w.eq(ImportTask::getTaskType, taskType);
        }
        w.orderByDesc(ImportTask::getCreatedAt).last("LIMIT " + Math.min(Math.max(limit, 1), 100));
        return importTaskMapper.selectList(w);
    }

    private Map<String, Object> buildPrecheckResult(String batchId, String fileName, int total, int valid,
                                                    List<Map<String, Object>> errors, long expireAt) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("batchId", batchId);
        res.put("fileName", fileName);
        res.put("total", total);
        res.put("validCount", valid);
        res.put("invalidCount", total - valid);
        res.put("errors", errors);
        res.put("expireAt", expireAt);
        return res;
    }

    private String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            return "[]";
        }
    }

    private static String col(List<String> row, int idx) {
        if (row == null || idx >= row.size() || row.get(idx) == null) {
            return "";
        }
        return row.get(idx).trim();
    }

    private static boolean hasHeader(List<String> firstRow, String cn, String en) {
        if (firstRow == null) {
            return false;
        }
        for (String v : firstRow) {
            if (v != null && (v.contains(cn) || v.toLowerCase().contains(en.toLowerCase()))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isBlankRow(List<String> row) {
        if (row == null || row.isEmpty()) {
            return true;
        }
        for (String v : row) {
            if (v != null && !v.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static String emptyToNull(String v) {
        return v == null || v.isEmpty() ? null : v;
    }

    private static void addRange(Map<String, List<LocalDate[]>> map, String key, LocalDate from, LocalDate to) {
        map.computeIfAbsent(key, k -> new ArrayList<>()).add(new LocalDate[]{from, to});
    }

    private static boolean overlapAny(List<LocalDate[]> ranges, LocalDate from, LocalDate to) {
        if (ranges == null) {
            return false;
        }
        for (LocalDate[] r : ranges) {
            if (PersonService.overlap(r[0], r[1], from, to)) {
                return true;
            }
        }
        return false;
    }
}
