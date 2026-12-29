package com.campus.access.controller;

import com.campus.access.common.PageResult;
import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.entity.ExportTask;
import com.campus.access.service.ExportService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/exports")
@RequiredArgsConstructor
public class ExportController {

    private final ExportService exportService;

    @PostMapping("/records")
    @RequirePerm("record:export")
    public Result<ExportTask> exportRecords(@RequestBody Map<String, Object> body) {
        Map<String, String> params = new HashMap<>();
        for (Map.Entry<String, Object> e : body.entrySet()) {
            if (e.getValue() != null) {
                params.put(e.getKey(), String.valueOf(e.getValue()));
            }
        }
        return Result.ok(exportService.submit(params));
    }

    @GetMapping("/{id}")
    public Result<ExportTask> get(@PathVariable Long id) {
        return Result.ok(exportService.getForCurrentUser(id));
    }

    @GetMapping("/{id}/download")
    public void download(@PathVariable Long id, HttpServletResponse response) {
        exportService.download(id, response);
    }

    @PostMapping("/{id}/retry")
    public Result<ExportTask> retry(@PathVariable Long id) {
        return Result.ok(exportService.retry(id));
    }

    @GetMapping
    @RequirePerm("export:audit")
    public Result<PageResult<ExportTask>> audit(@RequestParam(defaultValue = "1") long page,
                                                @RequestParam(defaultValue = "10") long size,
                                                @RequestParam(required = false) String userName,
                                                @RequestParam(required = false) String status,
                                                @RequestParam(required = false) String mode,
                                                @RequestParam(required = false) String startTime,
                                                @RequestParam(required = false) String endTime) {
        return Result.ok(exportService.auditList(page, size, userName, status, mode, startTime, endTime));
    }
}
