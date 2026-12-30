package com.campus.access.controller;

import com.campus.access.common.BusinessException;
import com.campus.access.common.OpLog;
import com.campus.access.common.PageResult;
import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.common.TimeUtil;
import com.campus.access.dto.RecordQuery;
import com.campus.access.dto.RecordVO;
import com.campus.access.service.RecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.Map;

@RestController
@RequestMapping("/api/records")
@RequiredArgsConstructor
public class RecordController {

    private final RecordService recordService;

    @GetMapping
    @RequirePerm("record:view")
    @OpLog(type = "QUERY", module = "通行记录", content = "多条件组合查询通行记录")
    public Result<PageResult<RecordVO>> query(@RequestParam Map<String, String> params) {
        RecordQuery q = recordService.buildQuery(params, "查询通行记录");
        boolean cursorMode = params.get("cursorTime") != null && !params.get("cursorTime").isEmpty()
                && params.get("cursorId") != null && !params.get("cursorId").isEmpty();
        if (cursorMode) {
            LocalDateTime cursorTime = TimeUtil.parseDateTime(params.get("cursorTime"));
            Long cursorId = parseLong(params.get("cursorId"), -1L);
            if (cursorTime == null || cursorId < 0) {
                throw new BusinessException("深分页游标格式错误");
            }
            long size = parseLong(params.get("size"), 10);
            return Result.ok(recordService.queryPageAfter(q, cursorTime, cursorId, size));
        }
        long page = parseLong(params.get("page"), 1);
        long size = parseLong(params.get("size"), 10);
        return Result.ok(recordService.queryPage(q, page, size));
    }

    @GetMapping("/{id}")
    @RequirePerm("record:view")
    @OpLog(type = "QUERY", module = "通行记录", content = "查看通行记录详情")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.ok(recordService.detail(id));
    }

    @GetMapping("/trace")
    @RequirePerm("trace:view")
    @OpLog(type = "QUERY", module = "人员轨迹", content = "查询人员通行轨迹")
    public Result<Map<String, Object>> trace(@RequestParam(required = false) Long personId,
                                             @RequestParam(required = false) String startDate,
                                             @RequestParam(required = false) String endDate) {
        return Result.ok(recordService.trace(personId, startDate, endDate));
    }

    @PostMapping("/{id}/claim")
    @RequirePerm("ingest:edit")
    public Result<Void> claim(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Long personId = body.get("personId") == null ? null : Long.valueOf(String.valueOf(body.get("personId")));
        String opinion = body.get("opinion") == null ? null : String.valueOf(body.get("opinion"));
        recordService.claim(id, personId, opinion);
        return Result.ok();
    }

    @PostMapping("/{id}/void")
    @RequirePerm("ingest:edit")
    public Result<Void> voidRecord(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        String opinion = body.get("opinion") == null ? null : String.valueOf(body.get("opinion"));
        recordService.voidRecord(id, opinion);
        return Result.ok();
    }

    private static long parseLong(String v, long def) {
        try {
            return v == null ? def : Long.parseLong(v.trim());
        } catch (Exception e) {
            return def;
        }
    }
}
