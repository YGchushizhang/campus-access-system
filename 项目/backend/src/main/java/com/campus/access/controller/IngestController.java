package com.campus.access.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.access.common.BusinessException;
import com.campus.access.common.PageResult;
import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.common.TimeUtil;
import com.campus.access.entity.AccessDevice;
import com.campus.access.entity.ImportTask;
import com.campus.access.entity.PassRecord;
import com.campus.access.entity.ReconcilePending;
import com.campus.access.entity.RejectLog;
import com.campus.access.mapper.AccessDeviceMapper;
import com.campus.access.mapper.ImportTaskMapper;
import com.campus.access.mapper.PassRecordMapper;
import com.campus.access.mapper.ReconcilePendingMapper;
import com.campus.access.mapper.RejectLogMapper;
import com.campus.access.security.AuthContext;
import com.campus.access.security.UserSession;
import com.campus.access.service.ArchiveService;
import com.campus.access.service.ExcelService;
import com.campus.access.service.ImportService;
import com.campus.access.service.OperationLogService;
import com.campus.access.service.ParamService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ingest")
@RequiredArgsConstructor
public class IngestController {

    private final ImportService importService;
    private final ExcelService excelService;
    private final ImportTaskMapper importTaskMapper;
    private final RejectLogMapper rejectLogMapper;
    private final AccessDeviceMapper deviceMapper;
    private final PassRecordMapper recordMapper;
    private final ReconcilePendingMapper reconcilePendingMapper;
    private final ArchiveService archiveService;
    private final OperationLogService operationLogService;
    private final ParamService paramService;
    private final ObjectMapper objectMapper;

    @GetMapping("/records/template")
    @RequirePerm("ingest:view")
    public void recordTemplate(HttpServletResponse response) {
        List<List<String>> head = ExcelService.head("事件唯一号", "设备编号", "人员标识(卡号/学号/工号/证件号)",
                "通行时间(yyyy-MM-dd HH:mm:ss)", "方向(进/出 或 IN/OUT)", "通行方式(刷卡/人脸/二维码/身份证)",
                "通行结果(成功/失败)", "失败原因(无权限通行/卡片过期/验证失败/其他)", "抓拍图片地址");
        excelService.writeToResponse(response, "通行记录导入模板.xlsx",
                new ExcelService.SheetData("通行记录导入模板", head, new ArrayList<>()));
    }

    @PostMapping("/records/precheck")
    @RequirePerm("ingest:edit")
    public Result<Map<String, Object>> precheckRecords(@RequestParam("file") MultipartFile file) {
        return Result.ok(importService.precheckRecords(file));
    }

    @PostMapping("/records/confirm")
    @RequirePerm("ingest:edit")
    public Result<Map<String, Object>> confirmRecords(@RequestBody Map<String, Object> body) {
        String batchId = body.get("batchId") == null ? null : String.valueOf(body.get("batchId"));
        if (batchId == null || batchId.isEmpty()) {
            throw new BusinessException("批次号缺失");
        }
        return Result.ok(importService.confirmRecords(batchId));
    }

    @GetMapping("/tasks")
    @RequirePerm("ingest:view")
    public Result<List<Map<String, Object>>> tasks(@RequestParam(required = false) String taskType,
                                                  @RequestParam(defaultValue = "20") int limit) {
        List<ImportTask> list = importService.importTasks(taskType, limit);
        List<Map<String, Object>> res = new ArrayList<>();
        for (ImportTask t : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", t.getId());
            m.put("batchId", t.getBatchId());
            m.put("taskType", t.getTaskType());
            m.put("fileName", t.getFileName());
            m.put("totalCount", t.getTotalCount());
            m.put("validCount", t.getValidCount());
            m.put("successCount", t.getSuccessCount());
            m.put("failCount", t.getFailCount());
            m.put("status", t.getStatus());
            m.put("operatorName", t.getOperatorName());
            m.put("createdAt", t.getCreatedAt());
            m.put("finishedAt", t.getFinishedAt());
            res.add(m);
        }
        return Result.ok(res);
    }

    @GetMapping("/rejects")
    @RequirePerm("ingest:view")
    public Result<PageResult<RejectLog>> rejects(@RequestParam(defaultValue = "1") long page,
                                                @RequestParam(defaultValue = "10") long size,
                                                @RequestParam(required = false) String deviceCode,
                                                @RequestParam(required = false) String eventId,
                                                @RequestParam(required = false) String startTime,
                                                @RequestParam(required = false) String endTime) {
        LambdaQueryWrapper<RejectLog> w = new LambdaQueryWrapper<>();
        if (deviceCode != null && !deviceCode.trim().isEmpty()) {
            w.like(RejectLog::getDeviceCode, deviceCode.trim());
        }
        if (eventId != null && !eventId.trim().isEmpty()) {
            w.like(RejectLog::getEventId, eventId.trim());
        }
        LocalDateTime start = TimeUtil.parseDateTime(startTime);
        LocalDateTime end = TimeUtil.parseDateTimeEnd(endTime);
        if (start != null) {
            w.ge(RejectLog::getCreatedAt, start);
        }
        if (end != null) {
            w.le(RejectLog::getCreatedAt, end);
        }
        w.orderByDesc(RejectLog::getCreatedAt);
        Page<RejectLog> p = rejectLogMapper.selectPage(new Page<>(Math.max(1, page), Math.min(Math.max(1, size), 100)), w);
        return Result.ok(new PageResult<>(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @GetMapping("/reject-logs")
    @RequirePerm({"ingest:view", "base:device"})
    public Result<List<Map<String, Object>>> recentRejects(@RequestParam(defaultValue = "20") int limit) {
        List<RejectLog> list = rejectLogMapper.selectList(new LambdaQueryWrapper<RejectLog>()
                .orderByDesc(RejectLog::getCreatedAt).last("LIMIT " + Math.min(Math.max(limit, 1), 100)));
        List<Map<String, Object>> res = new ArrayList<>();
        for (RejectLog r : list) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("deviceCode", r.getDeviceCode());
            m.put("eventId", r.getEventId());
            m.put("reason", r.getReason());
            m.put("createdAt", r.getCreatedAt());
            res.add(m);
        }
        return Result.ok(res);
    }

    @PostMapping("/reconcile")
    @RequirePerm("ingest:view")
    public Result<Map<String, Object>> reconcile(@RequestBody Map<String, Object> body) {
        Long deviceId = body.get("deviceId") == null ? null : Long.valueOf(String.valueOf(body.get("deviceId")));
        if (deviceId == null) {
            throw new BusinessException("请选择设备");
        }
        AccessDevice device = deviceMapper.selectById(deviceId);
        if (device == null) {
            throw new BusinessException(404, "设备不存在");
        }
        LocalDateTime start = TimeUtil.parseDateTime(str(body.get("startTime")));
        LocalDateTime end = TimeUtil.parseDateTimeEnd(str(body.get("endTime")));
        if (start == null || end == null) {
            throw new BusinessException("请选择对账时间窗口");
        }
        if (start.isAfter(end)) {
            throw new BusinessException("开始时间不能晚于结束时间");
        }
        if (Duration.between(start, end).toMinutes() > 31 * 1440L) {
            throw new BusinessException("对账时间窗口不能超过31天");
        }
        int gapMinutes = body.get("gapMinutes") == null
                ? paramService.getInt("reconcile_gap_minutes", 30)
                : Integer.parseInt(String.valueOf(body.get("gapMinutes")));
        if (gapMinutes < 1 || gapMinutes > 1440) {
            throw new BusinessException("缺失判定间隔应在 1~1440 分钟之间");
        }
        List<PassRecord> records = recordMapper.selectList(new LambdaQueryWrapper<PassRecord>()
                .select(PassRecord::getPassTime)
                .eq(PassRecord::getDeviceId, deviceId)
                .ne(PassRecord::getStatus, "VOID")
                .between(PassRecord::getPassTime, start, end)
                .orderByAsc(PassRecord::getPassTime));
        String notifyTarget = str(body.get("notifyTarget"));
        if (notifyTarget == null) {
            notifyTarget = "系统管理员";
        }
        List<Map<String, Object>> gaps = new ArrayList<>();
        int newlyNotified = 0;
        LocalDateTime cursor = start;
        for (PassRecord r : records) {
            LocalDateTime t = r.getPassTime();
            if (Duration.between(cursor, t).toMinutes() > gapMinutes) {
                Map<String, Object> g = recordGap(device, cursor, t, notifyTarget);
                gaps.add(g);
                if (Boolean.TRUE.equals(g.get("newlyNotified"))) {
                    newlyNotified++;
                }
            }
            if (t.isAfter(cursor)) {
                cursor = t;
            }
        }
        if (Duration.between(cursor, end).toMinutes() > gapMinutes) {
            Map<String, Object> g = recordGap(device, cursor, end, notifyTarget);
            gaps.add(g);
            if (Boolean.TRUE.equals(g.get("newlyNotified"))) {
                newlyNotified++;
            }
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("deviceId", device.getId());
        res.put("deviceCode", device.getDeviceCode());
        res.put("deviceName", device.getDeviceName());
        res.put("startTime", TimeUtil.format(start));
        res.put("endTime", TimeUtil.format(end));
        res.put("gapMinutes", gapMinutes);
        res.put("recordCount", records.size());
        res.put("pendingCount", gaps.size());
        res.put("newlyNotified", newlyNotified);
        res.put("notifyTarget", notifyTarget);
        res.put("gaps", gaps);
        return Result.ok(res);
    }

    private Map<String, Object> recordGap(AccessDevice device, LocalDateTime s, LocalDateTime e, String notifyTarget) {
        ReconcilePending existing = reconcilePendingMapper.selectOne(new LambdaQueryWrapper<ReconcilePending>()
                .eq(ReconcilePending::getDeviceId, device.getId())
                .eq(ReconcilePending::getStartTime, s)
                .eq(ReconcilePending::getEndTime, e)
                .last("LIMIT 1"));
        LocalDateTime now = LocalDateTime.now();
        boolean newlyNotified = false;
        ReconcilePending pending;
        if (existing == null) {
            pending = new ReconcilePending();
            pending.setDeviceId(device.getId());
            pending.setDeviceCode(device.getDeviceCode());
            pending.setStartTime(s);
            pending.setEndTime(e);
            pending.setGapMinutes((int) Duration.between(s, e).toMinutes());
            pending.setStatus("PENDING");
            pending.setNotified(1);
            pending.setNotifyTime(now);
            pending.setNotifyTarget(notifyTarget);
            reconcilePendingMapper.insert(pending);
            newlyNotified = true;
        } else {
            pending = existing;
            if (!"PENDING".equals(existing.getStatus())) {
                com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ReconcilePending> uw =
                        new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ReconcilePending>()
                                .eq(ReconcilePending::getId, existing.getId())
                                .set(ReconcilePending::getStatus, "PENDING")
                                .set(ReconcilePending::getNotified, 1)
                                .set(ReconcilePending::getNotifyTime, now)
                                .set(ReconcilePending::getNotifyTarget, notifyTarget)
                                .set(ReconcilePending::getHandledAt, null)
                                .set(ReconcilePending::getHandledBy, null)
                                .set(ReconcilePending::getRemark, null);
                reconcilePendingMapper.update(null, uw);
                pending.setStatus("PENDING");
                pending.setNotified(1);
                pending.setNotifyTime(now);
                pending.setNotifyTarget(notifyTarget);
                pending.setHandledAt(null);
                pending.setHandledBy(null);
                pending.setRemark(null);
                newlyNotified = true;
            } else if (existing.getNotified() == null || existing.getNotified() == 0) {
                existing.setNotified(1);
                existing.setNotifyTime(now);
                existing.setNotifyTarget(notifyTarget);
                reconcilePendingMapper.updateById(existing);
                newlyNotified = true;
            }
        }
        long minutes = Duration.between(s, e).toMinutes();
        if (newlyNotified) {
            operationLogService.log("RECONCILE", "数据接入",
                    "对账发现设备 " + device.getDeviceCode() + " 缺失时段 " + TimeUtil.format(s) + " ~ " + TimeUtil.format(e)
                            + "（" + minutes + " 分钟），已标记待处理并通知 " + notifyTarget);
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", pending.getId());
        m.put("startTime", TimeUtil.format(s));
        m.put("endTime", TimeUtil.format(e));
        m.put("minutes", minutes);
        m.put("status", pending.getStatus());
        m.put("notified", pending.getNotified());
        m.put("notifyTarget", pending.getNotifyTarget());
        m.put("newlyNotified", newlyNotified);
        return m;
    }

    @GetMapping("/reconcile-pending")
    @RequirePerm("ingest:view")
    public Result<PageResult<ReconcilePending>> reconcilePending(@RequestParam(defaultValue = "1") long page,
                                                                 @RequestParam(defaultValue = "10") long size,
                                                                 @RequestParam(required = false) Long deviceId,
                                                                 @RequestParam(required = false) String status,
                                                                 @RequestParam(required = false) String startTime,
                                                                 @RequestParam(required = false) String endTime) {
        LambdaQueryWrapper<ReconcilePending> w = new LambdaQueryWrapper<>();
        if (deviceId != null) {
            w.eq(ReconcilePending::getDeviceId, deviceId);
        }
        if (status != null && !status.trim().isEmpty()) {
            w.eq(ReconcilePending::getStatus, status.trim());
        }
        LocalDateTime start = TimeUtil.parseDateTime(startTime);
        LocalDateTime end = TimeUtil.parseDateTimeEnd(endTime);
        if (start != null) {
            w.ge(ReconcilePending::getStartTime, start);
        }
        if (end != null) {
            w.le(ReconcilePending::getEndTime, end);
        }
        w.orderByDesc(ReconcilePending::getStartTime);
        Page<ReconcilePending> p = reconcilePendingMapper.selectPage(
                new Page<>(Math.max(1, page), Math.min(Math.max(1, size), 100)), w);
        return Result.ok(new PageResult<>(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @PostMapping("/reconcile-pending/{id}/resolve")
    @RequirePerm("ingest:edit")
    public Result<Void> resolvePending(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        ReconcilePending pending = reconcilePendingMapper.selectById(id);
        if (pending == null) {
            throw new BusinessException(404, "待处理记录不存在");
        }
        if ("RESOLVED".equals(pending.getStatus())) {
            throw new BusinessException("该缺失时段已处理");
        }
        String remark = body == null ? null : str(body.get("remark"));
        UserSession session = AuthContext.get();
        LocalDateTime now = LocalDateTime.now();
        reconcilePendingMapper.update(null,
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ReconcilePending>()
                        .eq(ReconcilePending::getId, id)
                        .set(ReconcilePending::getStatus, "RESOLVED")
                        .set(ReconcilePending::getHandledAt, now)
                        .set(ReconcilePending::getHandledBy, session == null ? null : session.getUsername())
                        .set(ReconcilePending::getRemark, remark));
        operationLogService.log("RECONCILE", "数据接入",
                "对账缺失待处理 ID=" + id + "（设备 " + pending.getDeviceCode() + "，" + TimeUtil.format(pending.getStartTime())
                        + " ~ " + TimeUtil.format(pending.getEndTime()) + "）已标记处理" + (remark == null ? "" : "，说明：" + remark));
        return Result.ok();
    }

    @PostMapping("/reconcile-pending/notify")
    @RequirePerm("ingest:edit")
    public Result<Map<String, Object>> notifyPending(@RequestBody(required = false) Map<String, Object> body) {
        String notifyTarget = body == null ? null : str(body.get("notifyTarget"));
        if (notifyTarget == null) {
            notifyTarget = "系统管理员";
        }
        List<ReconcilePending> list;
        Object idsObj = body == null ? null : body.get("ids");
        if (idsObj instanceof List<?> raw && !raw.isEmpty()) {
            List<Long> ids = new ArrayList<>();
            for (Object o : raw) {
                ids.add(Long.valueOf(String.valueOf(o)));
            }
            list = reconcilePendingMapper.selectList(new LambdaQueryWrapper<ReconcilePending>()
                    .in(ReconcilePending::getId, ids)
                    .eq(ReconcilePending::getStatus, "PENDING"));
        } else {
            list = reconcilePendingMapper.selectList(new LambdaQueryWrapper<ReconcilePending>()
                    .eq(ReconcilePending::getStatus, "PENDING"));
        }
        LocalDateTime now = LocalDateTime.now();
        for (ReconcilePending p : list) {
            p.setNotified(1);
            p.setNotifyTime(now);
            p.setNotifyTarget(notifyTarget);
            reconcilePendingMapper.updateById(p);
        }
        if (!list.isEmpty()) {
            operationLogService.log("RECONCILE", "数据接入",
                    "重新通知对账缺失待处理 " + list.size() + " 条，通知对象：" + notifyTarget);
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("notified", list.size());
        res.put("notifyTarget", notifyTarget);
        return Result.ok(res);
    }

    @PostMapping("/archive/run")
    @RequirePerm("ingest:edit")
    public Result<Map<String, Object>> archiveRun() {
        int count = archiveService.archivePassRecords();
        operationLogService.log("ARCHIVE", "数据接入", "手动归档通行记录 " + count + " 条");
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("archivedCount", count);
        return Result.ok(res);
    }

    private static String str(Object o) {
        if (o == null) {
            return null;
        }
        String s = String.valueOf(o).trim();
        return s.isEmpty() ? null : s;
    }
}
