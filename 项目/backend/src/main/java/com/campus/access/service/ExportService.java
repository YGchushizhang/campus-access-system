package com.campus.access.service;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.ExcelWriter;
import com.alibaba.excel.write.metadata.WriteSheet;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.access.common.BusinessException;
import com.campus.access.common.MaskUtil;
import com.campus.access.common.PageResult;
import com.campus.access.common.TimeUtil;
import com.campus.access.dto.RecordQuery;
import com.campus.access.dto.RecordVO;
import com.campus.access.entity.ExportTask;
import com.campus.access.mapper.ExportTaskMapper;
import com.campus.access.security.UserSession;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ExportService {

    private final ExportTaskMapper exportTaskMapper;
    private final RecordService recordService;
    private final ParamService paramService;
    private final DictService dictService;
    private final AccessGuard accessGuard;
    private final OperationLogService operationLogService;
    private final ObjectMapper objectMapper;
    @Qualifier("exportExecutor")
    private final ThreadPoolTaskExecutor exportExecutor;

    @Value("${app.data-dir:./data}")
    private String dataDir;

    /** 服务重启时把上次进程残留的 RUNNING 任务标记为失败，允许用户重试 */
    @PostConstruct
    public void recoverInterruptedTasks() {
        List<ExportTask> running = exportTaskMapper.selectList(new LambdaQueryWrapper<ExportTask>()
                .eq(ExportTask::getStatus, "RUNNING"));
        for (ExportTask t : running) {
            t.setStatus("FAILED");
            t.setErrorMsg("服务重启导致导出任务中断，请重试");
            t.setFinishedAt(LocalDateTime.now());
            exportTaskMapper.updateById(t);
        }
    }

    /** 提交通行记录导出任务（同步/异步由条数门槛决定） */
    public ExportTask submit(Map<String, String> params) {
        UserSession session = accessGuard.current();
        RecordQuery q = recordService.buildQuery(params, "导出通行记录");
        long count = recordService.count(q);
        if (count == 0) {
            throw new BusinessException("当前查询结果为空，无法导出");
        }
        int threshold = paramService.getInt("export_sync_threshold", 10000);
        ExportTask task = new ExportTask();
        task.setUserId(session.getUserId());
        task.setUserName(session.getRealName() + "(" + session.getUsername() + ")");
        try {
            task.setConditions(objectMapper.writeValueAsString(q));
        } catch (Exception e) {
            throw new BusinessException("查询条件序列化失败");
        }
        task.setConditionText(recordService.conditionText(q));
        task.setRowCount((int) count);
        task.setMode(count <= threshold ? "SYNC" : "ASYNC");
        task.setStatus("RUNNING");
        exportTaskMapper.insert(task);

        if ("SYNC".equals(task.getMode())) {
            doExport(task.getId());
        } else {
            try {
                exportExecutor.execute(() -> doExport(task.getId()));
            } catch (TaskRejectedException e) {
                markFailed(task.getId(), "导出任务队列已满，请稍后重试");
            }
        }
        return exportTaskMapper.selectById(task.getId());
    }

    /** 执行导出文件生成（同步与异步共用） */
    public void doExport(Long taskId) {
        ExportTask task = exportTaskMapper.selectById(taskId);
        if (task == null) {
            return;
        }
        try {
            RecordQuery q = objectMapper.readValue(task.getConditions(), RecordQuery.class);
            String fileName = "通行记录导出_" + task.getId() + "_"
                    + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + ".xlsx";
            Path dir = Paths.get(dataDir, "exports");
            Files.createDirectories(dir);
            File file = dir.resolve(fileName).toFile();

            List<List<String>> infoHead = ExcelService.head("项目", "内容");
            List<List<Object>> infoRows = new ArrayList<>();
            infoRows.add(row("导出人", task.getUserName()));
            infoRows.add(row("导出时间", TimeUtil.format(LocalDateTime.now())));
            infoRows.add(row("查询条件", task.getConditionText()));
            infoRows.add(row("记录条数", String.valueOf(task.getRowCount())));
            infoRows.add(row("任务编号", String.valueOf(task.getId())));
            infoRows.add(row("说明", "本文件由校园门禁通行记录查询系统导出，身份证号、手机号已脱敏"));

            List<List<String>> head = ExcelService.head("序号", "事件唯一号", "通行时间", "姓名", "人员标识", "人员类别",
                    "院系", "楼宇", "门禁点位", "方向", "通行方式", "通行结果", "失败原因", "设备编号", "记录状态", "来源", "抓拍图片地址");

            try (OutputStream out = Files.newOutputStream(file.toPath())) {
                ExcelWriter writer = EasyExcel.write(out).autoCloseStream(false).build();
                try {
                    WriteSheet infoSheet = EasyExcel.writerSheet(0, "导出说明").head(infoHead).build();
                    writer.write(infoRows, infoSheet);
                    WriteSheet dataSheet = EasyExcel.writerSheet(1, "通行记录").head(head).build();
                    int batchSize = 2000;
                    int seq = 0;
                    RecordVO cursor = null;
                    while (true) {
                        List<RecordVO> batch = recordService.queryListByCursor(q, cursor, batchSize, true);
                        if (batch.isEmpty()) {
                            break;
                        }
                        List<List<Object>> rows = new ArrayList<>();
                        for (RecordVO r : batch) {
                            seq++;
                            List<Object> row = new ArrayList<>();
                            row.add(seq);
                            row.add(r.getEventId());
                            row.add(r.getPassTime());
                            row.add(r.getPersonName());
                            row.add(r.getPersonNo() == null ? "" : (MaskUtil.looksIdCard(r.getPersonNo())
                                    ? MaskUtil.mask(r.getPersonNo()) : r.getPersonNo()));
                            row.add(dictService.name("person_type", r.getPersonType()));
                            row.add(r.getDeptName());
                            row.add(r.getBuildingName());
                            row.add(r.getPointName());
                            row.add(dictService.name("direction", r.getDirection()));
                            row.add(dictService.name("pass_mode", r.getPassMode()));
                            row.add(dictService.name("pass_result", r.getPassResult()));
                            row.add(r.getFailReason() == null ? "" : dictService.name("fail_reason", r.getFailReason()));
                            row.add(r.getDeviceCode());
                            row.add(statusName(r.getStatus()));
                            row.add(sourceName(r.getSource()));
                            row.add(r.getSnapshotUrl());
                            rows.add(row);
                        }
                        writer.write(rows, dataSheet);
                        cursor = batch.get(batch.size() - 1);
                        if (batch.size() < batchSize) {
                            break;
                        }
                    }
                } finally {
                    writer.finish();
                }
            }
            task.setFileName(fileName);
            task.setFilePath("exports/" + fileName);
            task.setStatus("SUCCESS");
            task.setErrorMsg(null);
            task.setFinishedAt(LocalDateTime.now());
            exportTaskMapper.updateById(task);
            operationLogService.logAs(task.getUserId(), task.getUserName(), task.getUserName(), "EXPORT", "通行记录导出",
                    "导出通行记录成功：文件=" + fileName + "，条数=" + task.getRowCount() + "，条件=" + task.getConditionText(), "SUCCESS");
        } catch (Exception e) {
            markFailed(taskId, e.getMessage());
            task = exportTaskMapper.selectById(taskId);
            if (task != null) {
                operationLogService.logAs(task.getUserId(), task.getUserName(), task.getUserName(), "EXPORT", "通行记录导出",
                        "导出通行记录失败：" + e.getMessage(), "FAIL");
            }
        }
    }

    private void markFailed(Long taskId, String error) {
        ExportTask task = exportTaskMapper.selectById(taskId);
        if (task == null) {
            return;
        }
        task.setStatus("FAILED");
        task.setErrorMsg(error == null ? "导出失败" : (error.length() > 480 ? error.substring(0, 480) : error));
        task.setFinishedAt(LocalDateTime.now());
        exportTaskMapper.updateById(task);
    }

    public ExportTask getForCurrentUser(Long id) {
        ExportTask task = exportTaskMapper.selectById(id);
        if (task == null) {
            throw new BusinessException(404, "导出任务不存在");
        }
        UserSession session = accessGuard.current();
        if (!session.getUserId().equals(task.getUserId()) && !session.hasPerm("export:audit")) {
            throw new BusinessException(403, "无权查看该导出任务");
        }
        return task;
    }

    public void download(Long id, HttpServletResponse response) {
        ExportTask task = getForCurrentUser(id);
        if (!"SUCCESS".equals(task.getStatus())) {
            throw new BusinessException("导出任务尚未完成，无法下载");
        }
        Path file = Paths.get(dataDir, "exports", task.getFileName());
        if (!Files.exists(file)) {
            throw new BusinessException(404, "导出文件不存在或已被清理");
        }
        try (InputStream in = Files.newInputStream(file)) {
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                    ContentDisposition.attachment().filename(task.getFileName(), StandardCharsets.UTF_8).build().toString());
            in.transferTo(response.getOutputStream());
            response.getOutputStream().flush();
        } catch (Exception e) {
            throw new BusinessException("文件下载失败：" + e.getMessage());
        }
    }

    public ExportTask retry(Long id) {
        ExportTask task = getForCurrentUser(id);
        UserSession session = accessGuard.current();
        if (!session.getUserId().equals(task.getUserId()) && !session.hasPerm("export:audit")) {
            throw new BusinessException(403, "无权操作该导出任务");
        }
        if (!"FAILED".equals(task.getStatus())) {
            throw new BusinessException("仅失败任务可以重试");
        }
        ExportTask upd = new ExportTask();
        upd.setId(id);
        upd.setStatus("RUNNING");
        upd.setErrorMsg("");
        upd.setFinishedAt(null);
        exportTaskMapper.updateById(upd);
        try {
            exportExecutor.execute(() -> doExport(id));
        } catch (TaskRejectedException e) {
            markFailed(id, "导出任务队列已满，请稍后重试");
        }
        return exportTaskMapper.selectById(id);
    }

    public PageResult<ExportTask> auditList(long page, long size, String userName, String status, String mode,
                                            String startTime, String endTime) {
        LambdaQueryWrapper<ExportTask> w = new LambdaQueryWrapper<>();
        if (userName != null && !userName.trim().isEmpty()) {
            w.like(ExportTask::getUserName, userName.trim());
        }
        if (status != null && !status.isEmpty()) {
            w.eq(ExportTask::getStatus, status);
        }
        if (mode != null && !mode.isEmpty()) {
            w.eq(ExportTask::getMode, mode);
        }
        LocalDateTime start = TimeUtil.parseDateTime(startTime);
        LocalDateTime end = TimeUtil.parseDateTimeEnd(endTime);
        if (start != null) {
            w.ge(ExportTask::getCreatedAt, start);
        }
        if (end != null) {
            w.le(ExportTask::getCreatedAt, end);
        }
        w.orderByDesc(ExportTask::getCreatedAt);
        Page<ExportTask> p = exportTaskMapper.selectPage(new Page<>(Math.max(1, page), Math.min(Math.max(1, size), 100)), w);
        return new PageResult<>(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize());
    }

    private static List<Object> row(String k, String v) {
        List<Object> r = new ArrayList<>();
        r.add(k);
        r.add(v);
        return r;
    }

    private static String statusName(String s) {
        if (s == null) {
            return "";
        }
        return switch (s) {
            case "NORMAL" -> "正常";
            case "PENDING_CLAIM" -> "待认领";
            case "VOID" -> "已作废";
            default -> s;
        };
    }

    private static String sourceName(String s) {
        if (s == null) {
            return "";
        }
        return switch (s) {
            case "REALTIME" -> "实时上报";
            case "IMPORT" -> "批量导入";
            case "REPLAY" -> "离线补传";
            default -> s;
        };
    }
}
