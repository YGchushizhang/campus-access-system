package com.campus.access.security;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

@Data
public class UserSession {
    private String token;
    private Long userId;
    private String username;
    private String realName;
    private Long roleId;
    private String roleCode;
    private String roleName;
    private Long deptId;
    private String deptName;
    private String dataScope;
    private boolean maskEnabled;
    private Set<String> perms = new HashSet<>();
    private LocalDateTime loginTime = LocalDateTime.now();
    private volatile long lastActive = System.currentTimeMillis();

    public boolean isAllScope() {
        return "ALL".equals(dataScope);
    }

    public boolean hasPerm(String perm) {
        return perms != null && perms.contains(perm);
    }
}
