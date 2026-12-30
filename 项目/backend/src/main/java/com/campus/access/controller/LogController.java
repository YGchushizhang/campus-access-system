package com.campus.access.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.access.common.OpLog;
import com.campus.access.common.PageResult;
import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.common.TimeUtil;
import com.campus.access.entity.SysLoginLog;
import com.campus.access.entity.SysOperationLog;
import com.campus.access.mapper.SysLoginLogMapper;
import com.campus.access.mapper.SysOperationLogMapper;
import com.campus.access.service.ArchiveService;
import com.campus.access.service.ExcelService;
import com.campus.access.service.OperationLogService;
import com.campus.access.service.ParamService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/logs")
@RequiredArgsConstructor
public class LogController {

    private final SysOperationLogMapper operationLogMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final ExcelService excelService;
    private final ArchiveService archiveService;
    private final ParamService paramService;
    private final OperationLogService operationLogService;

    @GetMapping("/operation")
    @RequirePerm("system:log")
    public Result<PageResult<SysOperationLog>> operationLogs(@RequestParam(defaultValue = "1") long page,
                                                            @RequestParam(defaultValue = "10") long size,
                                                            @RequestParam(required = false) String logType,
                                                            @RequestParam(required = false) String operator,
                                                            @RequestParam(required = false) String result,
                                                            @RequestParam(required = false) String keyword,
                                                            @RequestParam(required = false) String startTime,
                                                            @RequestParam(required = false) String endTime) {
        LambdaQueryWrapper<SysOperationLog> w = operationWrapper(logType, operator, result, keyword, startTime, endTime);
        Page<SysOperationLog> p = operationLogMapper.selectPage(new Page<>(Math.max(1, page), Math.min(Math.max(1, size), 100)), w);
        return Result.ok(new PageResult<>(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @GetMapping("/login")
    @RequirePerm("system:log")
    public Result<PageResult<SysLoginLog>> loginLogs(@RequestParam(defaultValue = "1") long page,
                                                     @RequestParam(defaultValue = "10") long size,
                                                     @RequestParam(required = false) String username,
                                                     @RequestParam(required = false) Integer success,
                                                     @RequestParam(required = false) String startTime,
                                                     @RequestParam(required = false) String endTime) {
        LambdaQueryWrapper<SysLoginLog> w = loginWrapper(username, success, startTime, endTime);
        Page<SysLoginLog> p = loginLogMapper.selectPage(new Page<>(Math.max(1, page), Math.min(Math.max(1, size), 100)), w);
        return Result.ok(new PageResult<>(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @GetMapping("/operation/export")
    @RequirePerm("system:log:export")
    @OpLog(type = "EXPORT", module = "操作日志", content = "导出操作日志")
    public void exportOperationLogs(@RequestParam(required = false) String logType,
                                    @RequestParam(required = false) String operator,
                                    @RequestParam(required = false) String result,
                                    @RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) String startTime,
                                    @RequestParam(required = false) String endTime,
                                    HttpServletResponse response) {
        LambdaQueryWrapper<SysOperationLog> w = operationWrapper(logType, operator, result, keyword, startTime, endTime);
        w.last("LIMIT 50000");
        List<SysOperationLog> list = operationLogMapper.selectList(w);
        List<List<Object>> rows = new ArrayList<>();
        for (SysOperationLog l : list) {
            List<Object> r = new ArrayList<>();
            r.add(l.getId());
            r.add(l.getCreatedAt());
            r.add(l.getUsername());
            r.add(l.getRealName());
            r.add(l.getLogType());
            r.add(l.getModule());
            r.add(l.getContent());
            r.add(l.getMethod());
            r.add(l.getUrl());
            r.add(l.getIp());
            r.add(l.getResult());
            r.add(l.getCostMs());
            rows.add(r);
        }
        List<List<String>> head = ExcelService.head("ID", "时间", "账号", "姓名", "类型", "模块", "内容", "方法", "URL", "IP", "结果", "耗时(ms)");
        String fileName = "操作日志_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + ".xlsx";
        excelService.writeToResponse(response, fileName, new ExcelService.SheetData("操作日志", head, rows));
    }

    @GetMapping("/login/export")
    @RequirePerm("system:log:export")
    @OpLog(type = "EXPORT", module = "登录日志", content = "导出登录日志")
    public void exportLoginLogs(@RequestParam(required = false) String username,
                                @RequestParam(required = false) Integer success,
                                @RequestParam(required = false) String startTime,
                                @RequestParam(required = false) String endTime,
                                HttpServletResponse response) {
        LambdaQueryWrapper<SysLoginLog> w = loginWrapper(username, success, startTime, endTime);
        w.last("LIMIT 50000");
        List<SysLoginLog> list = loginLogMapper.selectList(w);
        List<List<Object>> rows = new ArrayList<>();
        for (SysLoginLog l : list) {
            List<Object> r = new ArrayList<>();
            r.add(l.getId());
            r.add(l.getCreatedAt());
            r.add(l.getUsername());
            r.add(l.getRealName());
            r.add(l.getSuccess() != null && l.getSuccess() == 1 ? "成功" : "失败");
            r.add(l.getIp());
            r.add(l.getMessage());
            rows.add(r);
        }
        List<List<String>> head = ExcelService.head("ID", "时间", "账号", "姓名", "结果", "IP", "说明");
        String fileName = "登录日志_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + ".xlsx";
        excelService.writeToResponse(response, fileName, new ExcelService.SheetData("登录日志", head, rows));
    }

    @GetMapping("/retention")
    @RequirePerm("system:log")
    public Result<Map<String, Object>> retention() {
        int retainDays = paramService.getInt("log_retain_days", 180);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("retainDays", retainDays);
        res.put("minRetainDays", 180);
        res.put("warning", retainDays < 180 ? "日志保留天数低于 180 天，已按 180 天执行归档" : null);
        return Result.ok(res);
    }

    @PostMapping("/archive/run")
    @RequirePerm("system:log")
    public Result<Map<String, Object>> archiveRun() {
        Map<String, Object> res = archiveService.archiveLogs();
        operationLogService.log("ARCHIVE", "系统日志", "手动归档日志：操作日志 " + res.get("operationArchived") + " 条，登录日志 " + res.get("loginArchived") + " 条");
        return Result.ok(res);
    }

    private LambdaQueryWrapper<SysOperationLog> operationWrapper(String logType, String operator, String result,
                                                                 String keyword, String startTime, String endTime) {
        LambdaQueryWrapper<SysOperationLog> w = new LambdaQueryWrapper<>();
        if (logType != null && !logType.isEmpty()) {
            w.eq(SysOperationLog::getLogType, logType);
        }
        if (operator != null && !operator.trim().isEmpty()) {
            String k = operator.trim();
            w.and(q -> q.like(SysOperationLog::getUsername, k).or().like(SysOperationLog::getRealName, k));
        }
        if (result != null && !result.isEmpty()) {
            w.eq(SysOperationLog::getResult, result);
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            w.like(SysOperationLog::getContent, keyword.trim());
        }
        LocalDateTime start = TimeUtil.parseDateTime(startTime);
        LocalDateTime end = TimeUtil.parseDateTimeEnd(endTime);
        if (start != null) {
            w.ge(SysOperationLog::getCreatedAt, start);
        }
        if (end != null) {
            w.le(SysOperationLog::getCreatedAt, end);
        }
        w.orderByDesc(SysOperationLog::getCreatedAt).orderByDesc(SysOperationLog::getId);
        return w;
    }

    private LambdaQueryWrapper<SysLoginLog> loginWrapper(String username, Integer success, String startTime, String endTime) {
        LambdaQueryWrapper<SysLoginLog> w = new LambdaQueryWrapper<>();
        if (username != null && !username.trim().isEmpty()) {
            String k = username.trim();
            w.and(q -> q.like(SysLoginLog::getUsername, k).or().like(SysLoginLog::getRealName, k));
        }
        if (success != null) {
            w.eq(SysLoginLog::getSuccess, success);
        }
        LocalDateTime start = TimeUtil.parseDateTime(startTime);
        LocalDateTime end = TimeUtil.parseDateTimeEnd(endTime);
        if (start != null) {
            w.ge(SysLoginLog::getCreatedAt, start);
        }
        if (end != null) {
            w.le(SysLoginLog::getCreatedAt, end);
        }
        w.orderByDesc(SysLoginLog::getCreatedAt).orderByDesc(SysLoginLog::getId);
        return w;
    }
}
