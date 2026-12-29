package com.campus.access.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.access.common.BusinessException;
import com.campus.access.common.Result;
import com.campus.access.entity.SysDepartment;
import com.campus.access.entity.SysLoginLog;
import com.campus.access.entity.SysRole;
import com.campus.access.entity.SysRolePermission;
import com.campus.access.entity.SysUser;
import com.campus.access.mapper.SysDepartmentMapper;
import com.campus.access.mapper.SysLoginLogMapper;
import com.campus.access.mapper.SysRoleMapper;
import com.campus.access.mapper.SysRolePermissionMapper;
import com.campus.access.mapper.SysUserMapper;
import com.campus.access.security.AuthContext;
import com.campus.access.security.CaptchaService;
import com.campus.access.security.SessionService;
import com.campus.access.security.UserSession;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysRolePermissionMapper rolePermMapper;
    private final SysDepartmentMapper deptMapper;
    private final SysLoginLogMapper loginLogMapper;
    private final PasswordEncoder passwordEncoder;
    private final CaptchaService captchaService;
    private final SessionService sessionService;

    @Value("${app.login-max-fail:5}")
    private int maxFail;
    @Value("${app.login-lock-minutes:10}")
    private int lockMinutes;

    @GetMapping("/captcha")
    public Result<Map<String, String>> captcha() {
        return Result.ok(captchaService.generate());
    }

    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody Map<String, String> body, HttpServletRequest request) {
        String username = trim(body.get("username"));
        String password = body.get("password");
        String captchaId = body.get("captchaId");
        String captchaCode = body.get("captchaCode");
        String ip = clientIp(request);
        if (username == null || password == null || password.isEmpty()) {
            throw new BusinessException("请输入账号和密码");
        }
        if (!captchaService.validate(captchaId, captchaCode)) {
            saveLoginLog(username, null, 0, ip, "验证码错误或已过期");
            throw new BusinessException("验证码错误或已过期");
        }
        SysUser user = userMapper.selectOne(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (user == null) {
            saveLoginLog(username, null, 0, ip, "账号不存在");
            throw new BusinessException("账号或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            saveLoginLog(username, user.getRealName(), 0, ip, "账号已停用");
            throw new BusinessException(403, "账号已停用，请联系管理员");
        }
        LocalDateTime now = LocalDateTime.now();
        if (user.getLockUntil() != null && user.getLockUntil().isAfter(now)) {
            long mins = Math.max(1, Duration.between(now, user.getLockUntil()).toMinutes() + 1);
            saveLoginLog(username, user.getRealName(), 0, ip, "账号处于锁定状态");
            throw new BusinessException(403, "账号已锁定，请约 " + mins + " 分钟后重试");
        }
        if (!passwordEncoder.matches(password, user.getPassword())) {
            int fails = (user.getFailCount() == null ? 0 : user.getFailCount()) + 1;
            user.setFailCount(fails);
            String msg;
            if (fails >= maxFail) {
                user.setLockUntil(now.plusMinutes(lockMinutes));
                user.setFailCount(0);
                msg = "连续 " + maxFail + " 次密码错误，账号已锁定 " + lockMinutes + " 分钟";
                saveLoginLog(username, user.getRealName(), 0, ip, "密码连续错误，账号锁定");
            } else {
                msg = "账号或密码错误，还可尝试 " + (maxFail - fails) + " 次";
                saveLoginLog(username, user.getRealName(), 0, ip, "密码错误(" + fails + "/" + maxFail + ")");
            }
            userMapper.updateById(user);
            throw new BusinessException(400, msg);
        }

        // 登录成功：重置失败计数，记录登录时间
        SysUser upd = new SysUser();
        upd.setId(user.getId());
        upd.setFailCount(0);
        upd.setLastLoginTime(now);
        userMapper.updateById(upd);
        user.setFailCount(0);
        user.setLockUntil(null);
        user.setLastLoginTime(now);

        SysRole role = roleMapper.selectById(user.getRoleId());
        if (role == null || role.getStatus() == null || role.getStatus() != 1) {
            saveLoginLog(username, user.getRealName(), 0, ip, "账号角色不存在或已停用");
            throw new BusinessException(403, "账号角色不存在或已停用");
        }
        List<SysRolePermission> rps = rolePermMapper.selectList(
                new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, role.getId()));
        Set<String> perms = new TreeSet<>();
        for (SysRolePermission rp : rps) {
            perms.add(rp.getPermCode());
        }
        String deptName = null;
        if (user.getDeptId() != null) {
            SysDepartment dept = deptMapper.selectById(user.getDeptId());
            deptName = dept == null ? null : dept.getDeptName();
        }
        UserSession session = sessionService.create(user, role.getRoleCode(), role.getRoleName(), deptName, perms);
        saveLoginLog(username, user.getRealName(), 1, ip, "登录成功");

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", session.getToken());
        data.put("user", buildUserInfo(session));
        data.put("perms", new ArrayList<>(perms));
        return Result.ok(data);
    }

    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest request) {
        String token = com.campus.access.security.AuthInterceptor.resolveToken(request);
        sessionService.remove(token);
        return Result.ok();
    }

    @GetMapping("/me")
    public Result<Map<String, Object>> me() {
        UserSession s = AuthContext.get();
        if (s == null) {
            throw new BusinessException(401, "未登录");
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("user", buildUserInfo(s));
        data.put("perms", new ArrayList<>(s.getPerms()));
        return Result.ok(data);
    }

    private Map<String, Object> buildUserInfo(UserSession s) {
        Map<String, Object> u = new LinkedHashMap<>();
        u.put("id", s.getUserId());
        u.put("username", s.getUsername());
        u.put("realName", s.getRealName());
        u.put("roleCode", s.getRoleCode());
        u.put("roleName", s.getRoleName());
        u.put("deptId", s.getDeptId());
        u.put("deptName", s.getDeptName());
        u.put("dataScope", s.getDataScope());
        u.put("maskEnabled", s.isMaskEnabled());
        return u;
    }

    private void saveLoginLog(String username, String realName, int success, String ip, String message) {
        try {
            SysLoginLog log = new SysLoginLog();
            log.setUsername(username);
            log.setRealName(realName);
            log.setSuccess(success);
            log.setIp(ip);
            log.setMessage(message);
            loginLogMapper.insert(log);
        } catch (Exception ignored) {
        }
    }

    private static String trim(String v) {
        return v == null ? null : v.trim();
    }

    private static String clientIp(HttpServletRequest request) {
        return com.campus.access.service.OperationLogService.clientIp(request);
    }
}
