package com.campus.access.controller;

import com.campus.access.common.Result;
import com.campus.access.service.EventReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 门禁设备/平台开放上报接口（以设备凭证鉴权，不走登录会话）
 */
@RestController
@RequestMapping("/api/open/events")
@RequiredArgsConstructor
public class OpenEventController {

    private final EventReportService eventReportService;

    @PostMapping("/report")
    public Result<Map<String, Object>> report(@RequestBody Map<String, Object> body,
                                              @RequestHeader(value = "X-Device-Credential", required = false) String credential) {
        return Result.ok(eventReportService.reportSingle(body, credential));
    }

    @PostMapping("/batch")
    public Result<Map<String, Object>> batch(@RequestBody Map<String, Object> body,
                                             @RequestHeader(value = "X-Device-Credential", required = false) String credential) {
        return Result.ok(eventReportService.reportBatch(body, credential));
    }
}
