package com.campus.access.service;

import com.campus.access.entity.SysOperationLog;
import com.campus.access.mapper.SysOperationLogMapper;
import com.campus.access.security.AuthContext;
import com.campus.access.security.UserSession;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

@Slf4j
@Service
@RequiredArgsConstructor
public class OperationLogService {

    private final SysOperationLogMapper operationLogMapper;

    public void log(String type, String module, String content) {
        log(type, module, content, "SUCCESS");
    }

    public void log(String type, String module, String content, String result) {
        log(type, module, content, result, null);
    }

    public void log(String type, String module, String content, String result, Integer costMs) {
        try {
            SysOperationLog e = new SysOperationLog();
            UserSession s = AuthContext.get();
            if (s != null) {
                e.setUserId(s.getUserId());
                e.setUsername(s.getUsername());
                e.setRealName(s.getRealName());
            }
            e.setLogType(type);
            e.setModule(module);
            e.setContent(truncate(content, 480));
            e.setResult(result);
            e.setCostMs(costMs);
            HttpServletRequest req = currentRequest();
            if (req != null) {
                e.setMethod(req.getMethod());
                e.setUrl(truncate(req.getRequestURI(), 240));
                e.setIp(clientIp(req));
            }
            operationLogMapper.insert(e);
        } catch (Exception ex) {
            log.warn("write operation log failed: {}", ex.getMessage());
        }
    }

    /** 异步线程中记录日志（无当前登录上下文时使用） */
    public void logAs(Long userId, String username, String realName, String type, String module, String content, String result) {
        try {
            SysOperationLog e = new SysOperationLog();
            e.setUserId(userId);
            e.setUsername(username);
            e.setRealName(realName);
            e.setLogType(type);
            e.setModule(module);
            e.setContent(truncate(content, 480));
            e.setResult(result);
            operationLogMapper.insert(e);
        } catch (Exception ex) {
            log.warn("write operation log failed: {}", ex.getMessage());
        }
    }

    private static String truncate(String v, int len) {
        if (v == null) {
            return null;
        }
        return v.length() <= len ? v : v.substring(0, len);
    }

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs) {
            return attrs.getRequest();
        }
        return null;
    }

    public static String clientIp(HttpServletRequest req) {
        if (req == null) {
            return null;
        }
        String ip = req.getHeader("X-Forwarded-For");
        if (ip != null && !ip.isEmpty()) {
            return ip.split(",")[0].trim();
        }
        return req.getRemoteAddr();
    }
}
