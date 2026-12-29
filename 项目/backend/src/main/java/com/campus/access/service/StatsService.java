package com.campus.access.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.access.common.BusinessException;
import com.campus.access.common.PageResult;
import com.campus.access.common.TimeUtil;
import com.campus.access.entity.AccessDevice;
import com.campus.access.entity.AccessPoint;
import com.campus.access.entity.Building;
import com.campus.access.entity.Campus;
import com.campus.access.entity.ReportSummary;
import com.campus.access.entity.SysDepartment;
import com.campus.access.mapper.AccessDeviceMapper;
import com.campus.access.mapper.AccessPointMapper;
import com.campus.access.mapper.BuildingMapper;
import com.campus.access.mapper.CampusMapper;
import com.campus.access.mapper.ReportSummaryMapper;
import com.campus.access.mapper.StatsMapper;
import com.campus.access.mapper.SysDepartmentMapper;
import com.campus.access.security.UserSession;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
@RequiredArgsConstructor
public class StatsService {

    private final StatsMapper statsMapper;
    private final AccessDeviceMapper deviceMapper;
    private final AccessPointMapper pointMapper;
    private final BuildingMapper buildingMapper;
    private final CampusMapper campusMapper;
    private final SysDepartmentMapper deptMapper;
    private final ReportSummaryMapper reportSummaryMapper;
    private final ParamService paramService;
    private final DictService dictService;
    private final ExcelService excelService;
    private final AccessGuard accessGuard;
    private final OperationLogService operationLogService;
    private final ObjectMapper objectMapper;

    @Value("${app.data-dir:./data}")
    private String dataDir;

    // ==================== 概览 ====================

    public Map<String, Object> overview(String dateStr, Long campusId) {
        LocalDate date = TimeUtil.parseDate(dateStr);
        if (date == null) {
            date = LocalDate.now();
        }
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.atTime(LocalTime.MAX);
        UserSession session = accessGuard.current();
        Long deptId = session.isAllScope() ? null : session.getDeptId();
        boolean noScope = !session.isAllScope() && deptId == null;

        long todayIn = 0;
        long todayOut = 0;
        long onCampus = 0;
        long todayAnomaly = 0;
        long todayTotal = 0;
        if (!noScope) {
            todayIn = nvl(statsMapper.countGatePass(start, end, "IN", campusId, null, null, deptId));
            todayOut = nvl(statsMapper.countGatePass(start, end, "OUT", campusId, null, null, deptId));
            onCampus = nvl(statsMapper.countOnCampus(LocalDateTime.now().minusDays(30), campusId, deptId));
            todayAnomaly = nvl(statsMapper.countAnomaly(start, end, campusId, null, null, deptId));
            todayTotal = nvl(statsMapper.countTotal(start, end, campusId, null, null, deptId));
        }

        int onlineMinutes = paramService.getInt("heartbeat_online_minutes", 5);
        LocalDateTime onlineAfter = LocalDateTime.now().minusMinutes(onlineMinutes);
        List<AccessDevice> devices = deviceMapper.selectList(new LambdaQueryWrapper<AccessDevice>().eq(AccessDevice::getStatus, 1));
        if (campusId != null) {
            Map<Long, AccessPoint> pm = new HashMap<>();
            for (AccessPoint p : pointMapper.selectList(null)) {
                pm.put(p.getId(), p);
            }
            Map<Long, Building> bm = new HashMap<>();
            for (Building b : buildingMapper.selectList(null)) {
                bm.put(b.getId(), b);
            }
            List<AccessDevice> filtered = new ArrayList<>();
            for (AccessDevice d : devices) {
                AccessPoint p = pm.get(d.getPointId());
                Building b = p == null ? null : bm.get(p.getBuildingId());
                if (b != null && campusId.equals(b.getCampusId())) {
                    filtered.add(d);
                }
            }
            devices = filtered;
        }
        int deviceTotal = devices.size();
        int deviceOnline = 0;
        for (AccessDevice d : devices) {
            if (d.getLastReportTime() != null && !d.getLastReportTime().isBefore(onlineAfter)) {
                deviceOnline++;
            }
        }
        double onlineRate = deviceTotal == 0 ? 0 : Math.round(deviceOnline * 1000.0 / deviceTotal) / 10.0;

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("date", date.toString());
        res.put("todayIn", todayIn);
        res.put("todayOut", todayOut);
        res.put("todayPass", todayIn + todayOut);
        res.put("todayTotal", todayTotal);
        res.put("currentOnCampus", onCampus);
        res.put("todayAnomaly", todayAnomaly);
        res.put("deviceTotal", deviceTotal);
        res.put("deviceOnline", deviceOnline);
        res.put("deviceOnlineRate", onlineRate);
        res.put("onlineThresholdMinutes", onlineMinutes);
        return res;
    }

    // ==================== 多维统计 ====================

    public Map<String, Object> analysis(Map<String, String> p) {
        String dimension = p.getOrDefault("dimension", "trend");
        if (!List.of("trend", "hour", "building", "point", "dept", "mode", "result", "anomalyRate").contains(dimension)) {
            throw new BusinessException("统计维度不合法");
        }
        String granularity = p.getOrDefault("granularity", "day");
        if (!List.of("day", "week", "month").contains(granularity)) {
            throw new BusinessException("时间粒度不合法");
        }
        LocalDate endDate = TimeUtil.parseDate(p.get("endDate"));
        LocalDate startDate = TimeUtil.parseDate(p.get("startDate"));
        int defaultDays = paramService.getInt("default_query_days", 7);
        int maxDays = paramService.getInt("stats_max_days", 365);
        if (startDate == null && endDate == null) {
            endDate = LocalDate.now();
            startDate = endDate.minusDays(defaultDays - 1L);
        } else if (startDate == null) {
            startDate = endDate.minusDays(defaultDays - 1L);
        } else if (endDate == null) {
            endDate = LocalDate.now();
        }
        if (startDate.isAfter(endDate)) {
            throw new BusinessException("开始日期不能晚于结束日期");
        }
        long span = ChronoUnit.DAYS.between(startDate, endDate) + 1;
        if (span > maxDays) {
            throw new BusinessException("统计时间范围不能超过 " + maxDays + " 天");
        }
        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.atTime(LocalTime.MAX);
        Long campusId = lng(p.get("campusId"));
        Long buildingId = lng(p.get("buildingId"));
        Long pointId = lng(p.get("pointId"));
        UserSession session = accessGuard.current();
        Long deptId = session.isAllScope() ? null : session.getDeptId();
        boolean noScope = !session.isAllScope() && deptId == null;

        String fmt = "day".equals(granularity) ? "%Y-%m-%d" : ("week".equals(granularity) ? "%x-W%v" : "%Y-%m");
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("dimension", dimension);
        res.put("granularity", granularity);
        res.put("startDate", startDate.toString());
        res.put("endDate", endDate.toString());
        List<Map<String, Object>> items = new ArrayList<>();
        long total = 0;
        long anomalyTotal = 0;

        if (!noScope) {
            if ("anomalyRate".equals(dimension)) {
                List<Map<String, Object>> totals = statsMapper.selectGroup("trend", fmt, start, end, campusId, buildingId, pointId, deptId);
                List<Map<String, Object>> anomalies = statsMapper.selectAnomalyGroup(fmt, start, end, campusId, buildingId, pointId, deptId);
                Map<String, long[]> merged = new TreeMap<>();
                for (Map<String, Object> r : totals) {
                    String name = String.valueOf(val(r, "name"));
                    merged.computeIfAbsent(name, k -> new long[2])[0] = toLong(val(r, "value"));
                }
                for (Map<String, Object> r : anomalies) {
                    String name = String.valueOf(val(r, "name"));
                    merged.computeIfAbsent(name, k -> new long[2])[1] = toLong(val(r, "value"));
                }
                for (Map.Entry<String, long[]> e : merged.entrySet()) {
                    long t = e.getValue()[0];
                    long a = e.getValue()[1];
                    total += t;
                    anomalyTotal += a;
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("name", e.getKey());
                    item.put("label", e.getKey());
                    item.put("value", t == 0 ? 0 : Math.round(a * 10000.0 / t) / 100.0);
                    item.put("total", t);
                    item.put("anomaly", a);
                    items.add(item);
                }
            } else {
                List<Map<String, Object>> rows = statsMapper.selectGroup(dimension, fmt, start, end, campusId, buildingId, pointId, deptId);
                if ("hour".equals(dimension)) {
                    Map<Integer, Long> map = new HashMap<>();
                    for (Map<String, Object> r : rows) {
                        map.put((int) toLong(val(r, "name")), toLong(val(r, "value")));
                    }
                    for (int h = 0; h < 24; h++) {
                        long v = map.getOrDefault(h, 0L);
                        total += v;
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("name", String.format("%02d:00", h));
                        item.put("label", String.format("%02d:00", h));
                        item.put("value", v);
                        items.add(item);
                    }
                } else if ("trend".equals(dimension)) {
                    Map<String, Long> map = new LinkedHashMap<>();
                    for (Map<String, Object> r : rows) {
                        map.put(String.valueOf(val(r, "name")), toLong(val(r, "value")));
                    }
                    for (String bucket : buckets(startDate, endDate, granularity)) {
                        long v = map.getOrDefault(bucket, 0L);
                        total += v;
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("name", bucket);
                        item.put("label", bucket);
                        item.put("value", v);
                        items.add(item);
                    }
                } else {
                    for (Map<String, Object> r : rows) {
                        String name = String.valueOf(val(r, "name"));
                        long v = toLong(val(r, "value"));
                        total += v;
                        String label = name;
                        if ("mode".equals(dimension)) {
                            label = dictService.name("pass_mode", name);
                        } else if ("result".equals(dimension)) {
                            label = dictService.name("pass_result", name);
                        }
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("name", name);
                        item.put("label", label);
                        item.put("value", v);
                        items.add(item);
                    }
                }
            }
        }
        res.put("items", items);
        res.put("total", total);
        if ("anomalyRate".equals(dimension)) {
            res.put("anomalyTotal", anomalyTotal);
            res.put("overallRate", total == 0 ? 0 : Math.round(anomalyTotal * 10000.0 / total) / 100.0);
        }
        return res;
    }

    private List<String> buckets(LocalDate start, LocalDate end, String granularity) {
        List<String> list = new ArrayList<>();
        if ("day".equals(granularity)) {
            for (LocalDate d = start; !d.isAfter(end); d = d.plusDays(1)) {
                list.add(d.toString());
            }
        } else if ("week".equals(granularity)) {
            LocalDate d = start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            while (!d.isAfter(end)) {
                list.add(d.get(IsoFields.WEEK_BASED_YEAR) + "-W" + String.format("%02d", d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)));
                d = d.plusWeeks(1);
            }
        } else {
            LocalDate d = start.withDayOfMonth(1);
            while (!d.isAfter(end)) {
                list.add(d.format(DateTimeFormatter.ofPattern("yyyy-MM")));
                d = d.plusMonths(1);
            }
        }
        return list;
    }

    // ==================== 报表导出 ====================

    public void exportReport(Map<String, String> p, HttpServletResponse response) {
        String reportType = p.getOrDefault("reportType", "DAILY");
        if (!List.of("DAILY", "WEEKLY", "CUSTOM").contains(reportType)) {
            throw new BusinessException("报表类型不合法");
        }
        LocalDate yesterday = LocalDate.now().minusDays(1);
        LocalDate endDate = TimeUtil.parseDate(p.get("endDate"));
        LocalDate startDate = TimeUtil.parseDate(p.get("startDate"));
        if (startDate == null && endDate == null) {
            if ("DAILY".equals(reportType)) {
                startDate = yesterday;
                endDate = yesterday;
            } else if ("WEEKLY".equals(reportType)) {
                endDate = yesterday;
                startDate = endDate.minusDays(6);
            } else {
                throw new BusinessException("请选择统计时间范围");
            }
        } else if (startDate == null) {
            startDate = endDate;
        } else if (endDate == null) {
            endDate = startDate;
        }
        if (startDate.isAfter(endDate)) {
            throw new BusinessException("开始日期不能晚于结束日期");
        }
        int maxDays = paramService.getInt("stats_max_days", 365);
        if (ChronoUnit.DAYS.between(startDate, endDate) + 1 > maxDays) {
            throw new BusinessException("统计时间范围不能超过 " + maxDays + " 天");
        }
        LocalDateTime start = startDate.atStartOfDay();
        LocalDateTime end = endDate.atTime(LocalTime.MAX);
        Long campusId = lng(p.get("campusId"));
        Long buildingId = lng(p.get("buildingId"));
        Long pointId = lng(p.get("pointId"));
        UserSession session = accessGuard.current();
        Long deptId = session.isAllScope() ? null : session.getDeptId();
        if (!session.isAllScope() && deptId == null) {
            throw new BusinessException(403, "账号未配置所属院系，无法导出报表");
        }
        ReportData d = collect(start, end, deptId, campusId, buildingId, pointId);
        String typeName = switch (reportType) {
            case "DAILY" -> "日报";
            case "WEEKLY" -> "周报";
            default -> "自定义报表";
        };
        List<ExcelService.SheetData> sheets = new ArrayList<>();
        List<List<Object>> infoRows = new ArrayList<>();
        infoRows.add(row("报表类型", typeName));
        infoRows.add(row("统计时间范围", startDate + " ~ " + endDate));
        infoRows.add(row("统计筛选", filterText(campusId, buildingId, pointId)));
        infoRows.add(row("导出人", session.getRealName() + "(" + session.getUsername() + ")"));
        infoRows.add(row("导出时间", TimeUtil.format(LocalDateTime.now())));
        infoRows.add(row("统计口径", "按通行时间归属，仅统计正常状态记录（待认领、已作废不参与统计）；异常数按异常发生时间统计"));
        sheets.add(new ExcelService.SheetData("报表说明", ExcelService.head("项目", "内容"), infoRows));
        sheets.add(metricSheet("汇总指标", d));
        sheets.add(trendSheet(d));
        sheets.add(distSheet("院系分布", "院系", "通行次数", d.deptDist));
        sheets.add(distSheet("楼宇分布", "楼宇", "通行次数", d.buildingDist));
        sheets.add(distSheet("时段分布", "时段", "通行次数", d.hourDist));
        sheets.add(distSheet("通行方式分布", "通行方式", "次数", d.modeDist));
        sheets.add(distSheet("通行结果分布", "通行结果", "次数", d.resultDist));
        String fileName = "通行统计报表_" + reportType + "_" + startDate + "_" + endDate + ".xlsx";
        excelService.writeToResponse(response, fileName, sheets.toArray(new ExcelService.SheetData[0]));
    }

    // ==================== 每日定时汇总 ====================

    public ReportSummary generateDaily(LocalDate date, String triggeredBy) {
        if (date == null) {
            date = LocalDate.now().minusDays(1);
        }
        LocalDateTime start = date.atStartOfDay();
        LocalDateTime end = date.atTime(LocalTime.MAX);
        ReportData d = collect(start, end, null, null, null, null);

        List<Map<String, Object>> anomalyTypeDist = new ArrayList<>();
        for (Map<String, Object> r : statsMapper.selectAnomalyTypeCounts(start, end, null, null, null, null)) {
            String type = String.valueOf(val(r, "name"));
            anomalyTypeDist.add(distItem(dictService.name("anomaly_type", type), toLong(val(r, "value"))));
        }

        ReportSummary existing = reportSummaryMapper.selectOne(new LambdaQueryWrapper<ReportSummary>()
                .eq(ReportSummary::getReportDate, date).eq(ReportSummary::getReportType, "DAILY"));
        int version = existing == null ? 1 : existing.getVersion() + 1;
        String fileName = "日报_" + date + "_v" + version + ".xlsx";

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("date", date.toString());
        summary.put("total", d.total);
        summary.put("gateIn", d.gateIn);
        summary.put("gateOut", d.gateOut);
        summary.put("success", d.success);
        summary.put("fail", d.fail);
        summary.put("anomalyCount", d.anomalyCount);
        summary.put("modeDist", d.modeDist);
        summary.put("buildingDist", d.buildingDist);
        summary.put("deptDist", d.deptDist);
        summary.put("anomalyTypeDist", anomalyTypeDist);

        List<ExcelService.SheetData> sheets = new ArrayList<>();
        List<List<Object>> infoRows = new ArrayList<>();
        infoRows.add(row("报表日期", date.toString()));
        infoRows.add(row("生成方式", "AUTO".equals(triggeredBy) ? "每日定时任务" : "手动生成"));
        infoRows.add(row("生成时间", TimeUtil.format(LocalDateTime.now())));
        infoRows.add(row("版本", "v" + version));
        infoRows.add(row("统计口径", "按通行时间归属，仅统计正常状态记录；异常数按异常发生时间统计"));
        sheets.add(new ExcelService.SheetData("日报说明", ExcelService.head("项目", "内容"), infoRows));
        sheets.add(metricSheet("汇总指标", d));
        sheets.add(distSheet("院系分布", "院系", "通行次数", d.deptDist));
        sheets.add(distSheet("楼宇分布", "楼宇", "通行次数", d.buildingDist));
        sheets.add(distSheet("时段分布", "时段", "通行次数", d.hourDist));
        sheets.add(distSheet("通行方式分布", "通行方式", "次数", d.modeDist));
        sheets.add(new ExcelService.SheetData("异常类型分布", ExcelService.head("异常类型", "异常数量"), toRows(anomalyTypeDist)));

        String errMsg = "生成失败";
        boolean ok = false;
        Path dir = Paths.get(dataDir, "reports");
        File file = dir.resolve(fileName).toFile();
        for (int attempt = 1; attempt <= 2; attempt++) {
            try {
                Files.createDirectories(dir);
                excelService.writeToFile(file, sheets.toArray(new ExcelService.SheetData[0]));
                ok = true;
                break;
            } catch (Exception e) {
                errMsg = e.getMessage() == null ? "生成失败" : e.getMessage();
            }
        }
        if (!ok) {
            // 已有成功版本时保留原记录与原文件，失败只记日志，避免把可用日报覆盖成失败状态
            boolean keepExistingSuccess = existing != null && "SUCCESS".equals(existing.getStatus());
            if (!keepExistingSuccess) {
                ReportSummary failed = existing == null ? new ReportSummary() : existing;
                failed.setReportDate(date);
                failed.setReportType("DAILY");
                failed.setFileName(fileName);
                failed.setFilePath("reports/" + fileName);
                failed.setVersion(version);
                failed.setTriggeredBy(triggeredBy);
                failed.setStatus("FAILED");
                failed.setErrorMsg(errMsg.length() > 480 ? errMsg.substring(0, 480) : errMsg);
                try {
                    failed.setSummaryJson(objectMapper.writeValueAsString(summary));
                } catch (Exception ignored) {
                    failed.setSummaryJson("{}");
                }
                if (existing == null) {
                    reportSummaryMapper.insert(failed);
                } else {
                    reportSummaryMapper.updateById(failed);
                }
            }
            try {
                if (existing == null || !fileName.equals(existing.getFileName())) {
                    Files.deleteIfExists(file.toPath());
                }
            } catch (Exception ignored) {
            }
            operationLogService.log("EXPORT", "每日汇总",
                    "生成每日汇总失败：" + date + " v" + version + "，原因=" + errMsg, "FAIL");
            throw new BusinessException("日报生成失败（已重试1次）：" + errMsg);
        }
        ReportSummary record = existing == null ? new ReportSummary() : existing;
        record.setReportDate(date);
        record.setReportType("DAILY");
        record.setFileName(fileName);
        record.setFilePath("reports/" + fileName);
        record.setVersion(version);
        record.setTriggeredBy(triggeredBy);
        record.setStatus("SUCCESS");
        record.setErrorMsg("");
        try {
            record.setSummaryJson(objectMapper.writeValueAsString(summary));
        } catch (Exception ignored) {
            record.setSummaryJson("{}");
        }
        if (existing == null) {
            reportSummaryMapper.insert(record);
        } else {
            reportSummaryMapper.updateById(record);
        }
        if (existing != null && existing.getFileName() != null && !existing.getFileName().equals(fileName)) {
            try {
                Files.deleteIfExists(Paths.get(dataDir, "reports", existing.getFileName()));
            } catch (Exception ignored) {
            }
        }
        operationLogService.log("EXPORT", "每日汇总", "生成每日汇总成功：" + date + " v" + version, "SUCCESS");
        return record;
    }

    public PageResult<ReportSummary> listSummaries(long page, long size, String startDate, String endDate) {
        LambdaQueryWrapper<ReportSummary> w = new LambdaQueryWrapper<>();
        LocalDate s = TimeUtil.parseDate(startDate);
        LocalDate e = TimeUtil.parseDate(endDate);
        if (s != null) {
            w.ge(ReportSummary::getReportDate, s);
        }
        if (e != null) {
            w.le(ReportSummary::getReportDate, e);
        }
        w.orderByDesc(ReportSummary::getReportDate);
        Page<ReportSummary> p = reportSummaryMapper.selectPage(new Page<>(Math.max(1, page), Math.min(Math.max(1, size), 100)), w);
        return new PageResult<>(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize());
    }

    public void downloadSummary(Long id, HttpServletResponse response) {
        ReportSummary s = reportSummaryMapper.selectById(id);
        if (s == null) {
            throw new BusinessException(404, "汇总记录不存在");
        }
        if (!"SUCCESS".equals(s.getStatus())) {
            throw new BusinessException("该汇总生成失败，无文件可下载");
        }
        Path file = Paths.get(dataDir, "reports", s.getFileName());
        if (!Files.exists(file)) {
            throw new BusinessException(404, "汇总文件不存在");
        }
        try (InputStream in = Files.newInputStream(file)) {
            response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition",
                    org.springframework.http.ContentDisposition.attachment()
                            .filename(s.getFileName(), StandardCharsets.UTF_8).build().toString());
            in.transferTo(response.getOutputStream());
            response.getOutputStream().flush();
        } catch (Exception e) {
            throw new BusinessException("下载失败：" + e.getMessage());
        }
    }

    // ==================== 数据采集与报表结构 ====================

    private static class ReportData {
        long total;
        long gateIn;
        long gateOut;
        long success;
        long fail;
        long anomalyCount;
        List<Map<String, Object>> trend = new ArrayList<>();
        List<Map<String, Object>> deptDist = new ArrayList<>();
        List<Map<String, Object>> buildingDist = new ArrayList<>();
        List<Map<String, Object>> hourDist = new ArrayList<>();
        List<Map<String, Object>> modeDist = new ArrayList<>();
        List<Map<String, Object>> resultDist = new ArrayList<>();
    }

    private ReportData collect(LocalDateTime start, LocalDateTime end, Long deptId,
                               Long campusId, Long buildingId, Long pointId) {
        ReportData d = new ReportData();
        d.total = nvl(statsMapper.countTotal(start, end, campusId, buildingId, pointId, deptId));
        d.gateIn = nvl(statsMapper.countGatePass(start, end, "IN", campusId, buildingId, pointId, deptId));
        d.gateOut = nvl(statsMapper.countGatePass(start, end, "OUT", campusId, buildingId, pointId, deptId));
        d.anomalyCount = nvl(statsMapper.countAnomaly(start, end, campusId, buildingId, pointId, deptId));

        Map<String, Long> dayMap = new TreeMap<>();
        for (Map<String, Object> r : statsMapper.selectGroup("trend", "%Y-%m-%d", start, end, campusId, buildingId, pointId, deptId)) {
            dayMap.put(String.valueOf(val(r, "name")), toLong(val(r, "value")));
        }
        Map<String, Long> dayAnomaly = new TreeMap<>();
        for (Map<String, Object> r : statsMapper.selectAnomalyGroup("%Y-%m-%d", start, end, campusId, buildingId, pointId, deptId)) {
            dayAnomaly.put(String.valueOf(val(r, "name")), toLong(val(r, "value")));
        }
        for (Map.Entry<String, Long> e : dayMap.entrySet()) {
            long t = e.getValue();
            long a = dayAnomaly.getOrDefault(e.getKey(), 0L);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", e.getKey());
            item.put("total", t);
            item.put("anomaly", a);
            item.put("rate", t == 0 ? 0 : Math.round(a * 10000.0 / t) / 100.0);
            d.trend.add(item);
        }
        d.deptDist = toItems(statsMapper.selectGroup("dept", "%Y-%m-%d", start, end, campusId, buildingId, pointId, deptId), null);
        d.buildingDist = toItems(statsMapper.selectGroup("building", "%Y-%m-%d", start, end, campusId, buildingId, pointId, deptId), null);
        d.modeDist = toItems(statsMapper.selectGroup("mode", "%Y-%m-%d", start, end, campusId, buildingId, pointId, deptId), "pass_mode");
        d.resultDist = toItems(statsMapper.selectGroup("result", "%Y-%m-%d", start, end, campusId, buildingId, pointId, deptId), "pass_result");
        d.hourDist = hourItems(statsMapper.selectGroup("hour", "%Y-%m-%d", start, end, campusId, buildingId, pointId, deptId));
        for (Map<String, Object> i : d.resultDist) {
            if ("SUCCESS".equals(i.get("name"))) {
                d.success = toLong(i.get("value"));
            } else if ("FAIL".equals(i.get("name"))) {
                d.fail = toLong(i.get("value"));
            }
        }
        return d;
    }

    private String filterText(Long campusId, Long buildingId, Long pointId) {
        List<String> parts = new ArrayList<>();
        if (campusId != null) {
            Campus campus = campusMapper.selectById(campusId);
            parts.add("校区:" + (campus == null ? campusId : campus.getCampusName()));
        }
        if (buildingId != null) {
            Building building = buildingMapper.selectById(buildingId);
            parts.add("楼宇:" + (building == null ? buildingId : building.getBuildingName()));
        }
        if (pointId != null) {
            AccessPoint point = pointMapper.selectById(pointId);
            parts.add("点位:" + (point == null ? pointId : point.getPointName()));
        }
        return parts.isEmpty() ? "全部" : String.join("；", parts);
    }

    private List<Map<String, Object>> toItems(List<Map<String, Object>> rows, String dictCode) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> r : rows) {
            String name = String.valueOf(val(r, "name"));
            long value = toLong(val(r, "value"));
            if ("null".equals(name)) {
                continue;
            }
            list.add(distItem(dictCode == null ? name : dictService.name(dictCode, name), value, name));
        }
        return list;
    }

    private List<Map<String, Object>> hourItems(List<Map<String, Object>> rows) {
        Map<Integer, Long> map = new HashMap<>();
        for (Map<String, Object> r : rows) {
            map.put((int) toLong(val(r, "name")), toLong(val(r, "value")));
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (int h = 0; h < 24; h++) {
            list.add(distItem(String.format("%02d:00", h), map.getOrDefault(h, 0L)));
        }
        return list;
    }

    private Map<String, Object> distItem(String label, long value) {
        return distItem(label, value, null);
    }

    private Map<String, Object> distItem(String label, long value, String code) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("label", label);
        m.put("name", code == null ? label : code);
        m.put("value", value);
        return m;
    }

    private ExcelService.SheetData metricSheet(String name, ReportData d) {
        List<List<Object>> rows = new ArrayList<>();
        rows.add(row("通行记录总数", String.valueOf(d.total)));
        rows.add(row("校门进校人次（成功）", String.valueOf(d.gateIn)));
        rows.add(row("校门出校人次（成功）", String.valueOf(d.gateOut)));
        rows.add(row("通行成功次数", String.valueOf(d.success)));
        rows.add(row("通行失败次数", String.valueOf(d.fail)));
        rows.add(row("异常记录数", String.valueOf(d.anomalyCount)));
        rows.add(row("异常率(%)", d.total == 0 ? "0" : String.valueOf(Math.round(d.anomalyCount * 10000.0 / d.total) / 100.0)));
        return new ExcelService.SheetData(name, ExcelService.head("指标", "数值"), rows);
    }

    private ExcelService.SheetData trendSheet(ReportData d) {
        List<List<Object>> rows = new ArrayList<>();
        for (Map<String, Object> item : d.trend) {
            List<Object> r = new ArrayList<>();
            r.add(item.get("name"));
            r.add(item.get("total"));
            r.add(item.get("anomaly"));
            r.add(item.get("rate"));
            rows.add(r);
        }
        return new ExcelService.SheetData("每日趋势", ExcelService.head("日期", "通行次数", "异常数", "异常率(%)"), rows);
    }

    private ExcelService.SheetData distSheet(String sheetName, String col1, String col2, List<Map<String, Object>> items) {
        List<List<Object>> rows = new ArrayList<>();
        for (Map<String, Object> item : items) {
            List<Object> r = new ArrayList<>();
            r.add(item.get("label"));
            r.add(item.get("value"));
            rows.add(r);
        }
        return new ExcelService.SheetData(sheetName, ExcelService.head(col1, col2), rows);
    }

    private List<List<Object>> toRows(List<Map<String, Object>> items) {
        List<List<Object>> rows = new ArrayList<>();
        for (Map<String, Object> item : items) {
            List<Object> r = new ArrayList<>();
            r.add(item.get("label"));
            r.add(item.get("value"));
            rows.add(r);
        }
        return rows;
    }

    private static List<Object> row(String k, String v) {
        List<Object> r = new ArrayList<>();
        r.add(k);
        r.add(v);
        return r;
    }

    private static Object val(Map<String, Object> map, String key) {
        if (map == null) {
            return null;
        }
        if (map.containsKey(key)) {
            return map.get(key);
        }
        if (map.containsKey(key.toUpperCase())) {
            return map.get(key.toUpperCase());
        }
        for (Map.Entry<String, Object> e : map.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(key)) {
                return e.getValue();
            }
        }
        return null;
    }

    private static long toLong(Object o) {
        if (o == null) {
            return 0;
        }
        if (o instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(o));
        } catch (Exception e) {
            return 0;
        }
    }

    private static long nvl(Long v) {
        return v == null ? 0 : v;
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
