package com.campus.access.security;

import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.service.OperationLogService;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    private final SessionService sessionService;
    private final OperationLogService operationLogService;
    private final ObjectMapper objectMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        if (!(handler instanceof HandlerMethod handlerMethod)) {
            return true;
        }
        String token = resolveToken(request);
        UserSession session = sessionService.validate(token);
        if (session == null) {
            AuthContext.clear();
            write(response, 401, Result.fail(401, "未登录或会话已超时，请重新登录"));
            return false;
        }
        AuthContext.set(session);

        RequirePerm perm = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getMethod(), RequirePerm.class);
        if (perm == null) {
            perm = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), RequirePerm.class);
        }
        if (perm != null && !hasPermission(session, perm)) {
            operationLogService.log("AUTH", "访问控制",
                    "越权访问功能：" + request.getMethod() + " " + request.getRequestURI() + "，所需权限 " + String.join(",", perm.value()),
                    "DENIED");
            AuthContext.clear();
            write(response, 403, Result.fail(403, "无权限访问该功能"));
            return false;
        }
        return true;
    }

    private boolean hasPermission(UserSession session, RequirePerm perm) {
        if (perm.value().length == 0) {
            return true;
        }
        if (perm.requireAll()) {
            for (String p : perm.value()) {
                if (!session.hasPerm(p)) {
                    return false;
                }
            }
            return true;
        }
        for (String p : perm.value()) {
            if (session.hasPerm(p)) {
                return true;
            }
        }
        return false;
    }

    public static String resolveToken(HttpServletRequest request) {
        String auth = request.getHeader("Authorization");
        if (auth != null && auth.startsWith("Bearer ")) {
            return auth.substring(7).trim();
        }
        String token = request.getParameter("token");
        if (token != null && !token.isEmpty()) {
            return token;
        }
        return request.getHeader("X-Token");
    }

    private void write(HttpServletResponse response, int status, Result<?> body) throws Exception {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(objectMapper.writeValueAsString(body));
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        AuthContext.clear();
    }
}
