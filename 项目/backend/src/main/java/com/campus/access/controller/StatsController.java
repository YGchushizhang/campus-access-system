package com.campus.access.controller;

import com.campus.access.common.OpLog;
import com.campus.access.common.PageResult;
import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.common.TimeUtil;
import com.campus.access.entity.ReportSummary;
import com.campus.access.service.StatsService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
public class StatsController {

    private final StatsService statsService;

    @GetMapping("/overview")
    @RequirePerm({"dashboard:view", "stats:view"})
    public Result<Map<String, Object>> overview(@RequestParam(required = false) String date,
                                                @RequestParam(required = false) Long campusId) {
        return Result.ok(statsService.overview(date, campusId));
    }

    @GetMapping("/analysis")
    @RequirePerm("stats:view")
    public Result<Map<String, Object>> analysis(@RequestParam Map<String, String> params) {
        return Result.ok(statsService.analysis(params));
    }

    @PostMapping("/report/export")
    @RequirePerm("stats:export")
    @OpLog(type = "EXPORT", module = "统计报表", content = "导出统计报表")
    public void exportReport(@RequestBody Map<String, Object> body, HttpServletResponse response) {
        Map<String, String> params = new HashMap<>();
        for (Map.Entry<String, Object> e : body.entrySet()) {
            if (e.getValue() != null) {
                params.put(e.getKey(), String.valueOf(e.getValue()));
            }
        }
        statsService.exportReport(params, response);
    }

    @PostMapping("/daily-summary/generate")
    @RequirePerm("stats:export")
    public Result<ReportSummary> generateDaily(@RequestBody(required = false) Map<String, Object> body) {
        LocalDate date = LocalDate.now().minusDays(1);
        if (body != null && body.get("date") != null) {
            LocalDate d = TimeUtil.parseDate(String.valueOf(body.get("date")));
            if (d != null) {
                date = d;
            }
        }
        return Result.ok(statsService.generateDaily(date, "MANUAL"));
    }

    @GetMapping("/daily-summary")
    @RequirePerm("stats:export")
    public Result<PageResult<ReportSummary>> listSummary(@RequestParam(defaultValue = "1") long page,
                                                         @RequestParam(defaultValue = "10") long size,
                                                         @RequestParam(required = false) String startDate,
                                                         @RequestParam(required = false) String endDate) {
        return Result.ok(statsService.listSummaries(page, size, startDate, endDate));
    }

    @GetMapping("/daily-summary/{id}/download")
    @RequirePerm("stats:export")
    public void downloadSummary(@PathVariable Long id, HttpServletResponse response) {
        statsService.downloadSummary(id, response);
    }
}
