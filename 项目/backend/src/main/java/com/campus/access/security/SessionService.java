package com.campus.access.security;

import com.campus.access.entity.SysUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class SessionService {

    @Value("${app.session-timeout-minutes:30}")
    private int timeoutMinutes;

    private final Map<String, UserSession> sessions = new ConcurrentHashMap<>();

    public UserSession create(SysUser user, String roleCode, String roleName, String deptName, Set<String> perms) {
        UserSession s = new UserSession();
        s.setToken(UUID.randomUUID().toString().replace("-", ""));
        s.setUserId(user.getId());
        s.setUsername(user.getUsername());
        s.setRealName(user.getRealName());
        s.setRoleId(user.getRoleId());
        s.setRoleCode(roleCode);
        s.setRoleName(roleName);
        s.setDeptId(user.getDeptId());
        s.setDeptName(deptName);
        s.setDataScope(user.getDataScope());
        s.setMaskEnabled(user.getMaskEnabled() == null || user.getMaskEnabled() == 1);
        s.setPerms(perms);
        s.setLoginTime(LocalDateTime.now());
        s.setLastActive(System.currentTimeMillis());
        sessions.put(s.getToken(), s);
        return s;
    }

    public UserSession validate(String token) {
        if (token == null || token.isEmpty()) {
            return null;
        }
        UserSession s = sessions.get(token);
        if (s == null) {
            return null;
        }
        long now = System.currentTimeMillis();
        if (now - s.getLastActive() > timeoutMinutes * 60_000L) {
            sessions.remove(token);
            return null;
        }
        s.setLastActive(now);
        return s;
    }

    public void remove(String token) {
        if (token != null) {
            sessions.remove(token);
        }
    }

    public void removeByUserId(Long userId) {
        if (userId != null) {
            sessions.entrySet().removeIf(e -> userId.equals(e.getValue().getUserId()));
        }
    }
}
