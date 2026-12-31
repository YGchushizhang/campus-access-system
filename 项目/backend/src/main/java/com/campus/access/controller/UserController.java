package com.campus.access.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.access.common.BusinessException;
import com.campus.access.common.PageResult;
import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.entity.SysDepartment;
import com.campus.access.entity.SysRole;
import com.campus.access.entity.SysUser;
import com.campus.access.mapper.SysDepartmentMapper;
import com.campus.access.mapper.SysRoleMapper;
import com.campus.access.mapper.SysUserMapper;
import com.campus.access.security.AuthContext;
import com.campus.access.security.SessionService;
import com.campus.access.service.OperationLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysDepartmentMapper deptMapper;
    private final PasswordEncoder passwordEncoder;
    private final SessionService sessionService;
    private final OperationLogService operationLogService;

    @GetMapping
    @RequirePerm("system:user")
    public Result<PageResult<Map<String, Object>>> list(@RequestParam(defaultValue = "1") long page,
                                                        @RequestParam(defaultValue = "10") long size,
                                                        @RequestParam(required = false) String keyword,
                                                        @RequestParam(required = false) Long roleId,
                                                        @RequestParam(required = false) Integer status) {
        LambdaQueryWrapper<SysUser> w = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.trim().isEmpty()) {
            String k = keyword.trim();
            w.and(q -> q.like(SysUser::getUsername, k).or().like(SysUser::getRealName, k));
        }
        if (roleId != null) {
            w.eq(SysUser::getRoleId, roleId);
        }
        if (status != null) {
            w.eq(SysUser::getStatus, status);
        }
        w.orderByAsc(SysUser::getId);
        Page<SysUser> p = userMapper.selectPage(new Page<>(page, Math.min(size, 100)), w);
        Map<Long, SysRole> roleMap = new HashMap<>();
        for (SysRole r : roleMapper.selectList(null)) {
            roleMap.put(r.getId(), r);
        }
        Map<Long, SysDepartment> deptMap = new HashMap<>();
        for (SysDepartment d : deptMapper.selectList(null)) {
            deptMap.put(d.getId(), d);
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (SysUser u : p.getRecords()) {
            SysRole r = roleMap.get(u.getRoleId());
            SysDepartment d = u.getDeptId() == null ? null : deptMap.get(u.getDeptId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", u.getId());
            m.put("username", u.getUsername());
            m.put("realName", u.getRealName());
            m.put("roleId", u.getRoleId());
            m.put("roleName", r == null ? null : r.getRoleName());
            m.put("roleCode", r == null ? null : r.getRoleCode());
            m.put("deptId", u.getDeptId());
            m.put("deptName", d == null ? null : d.getDeptName());
            m.put("dataScope", u.getDataScope());
            m.put("maskEnabled", u.getMaskEnabled());
            m.put("status", u.getStatus());
            m.put("lockUntil", u.getLockUntil());
            m.put("lastLoginTime", u.getLastLoginTime());
            m.put("createdAt", u.getCreatedAt());
            list.add(m);
        }
        return Result.ok(new PageResult<>(list, p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @PostMapping
    @RequirePerm("system:user:edit")
    public Result<Void> create(@RequestBody Map<String, Object> body) {
        String username = str(body.get("username"));
        String password = str(body.get("password"));
        String realName = str(body.get("realName"));
        Long roleId = lng(body.get("roleId"));
        if (username == null || username.isEmpty()) {
            throw new BusinessException("账号不能为空");
        }
        if (password == null || password.length() < 6) {
            throw new BusinessException("口令长度不能少于6位");
        }
        if (realName == null || realName.isEmpty()) {
            throw new BusinessException("姓名不能为空");
        }
        if (roleId == null || roleMapper.selectById(roleId) == null) {
            throw new BusinessException("请选择有效角色");
        }
        Long exists = userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (exists > 0) {
            throw new BusinessException(409, "账号已存在");
        }
        SysUser u = new SysUser();
        u.setUsername(username);
        u.setPassword(passwordEncoder.encode(password));
        u.setRealName(realName);
        u.setRoleId(roleId);
        u.setDeptId(lng(body.get("deptId")));
        String scope = str(body.get("dataScope"));
        if (!"ALL".equals(scope) && !"DEPT".equals(scope)) {
            throw new BusinessException("请设置数据范围（全校/本院系）");
        }
        if ("DEPT".equals(scope) && u.getDeptId() == null) {
            throw new BusinessException("数据范围为“本院系”时必须选择所属院系");
        }
        u.setDataScope(scope);
        u.setMaskEnabled(body.get("maskEnabled") == null ? 1 : Integer.parseInt(String.valueOf(body.get("maskEnabled"))));
        u.setStatus(body.get("status") == null ? 1 : Integer.parseInt(String.valueOf(body.get("status"))));
        u.setFailCount(0);
        userMapper.insert(u);
        operationLogService.log("PERM_CHANGE", "用户管理",
                "新增账号 " + username + "，角色ID=" + roleId + "，数据范围=" + scope + "，所属院系ID=" + u.getDeptId());
        return Result.ok();
    }

    @PutMapping("/{id}")
    @RequirePerm("system:user:edit")
    public Result<Void> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        SysUser old = userMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("账号不存在");
        }
        String realName = str(body.get("realName"));
        Long roleId = lng(body.get("roleId"));
        String scope = str(body.get("dataScope"));
        Long deptId = lng(body.get("deptId"));
        Integer maskEnabled = body.get("maskEnabled") == null ? old.getMaskEnabled() : Integer.parseInt(String.valueOf(body.get("maskEnabled")));
        if (realName == null || realName.isEmpty()) {
            throw new BusinessException("姓名不能为空");
        }
        if (roleId == null || roleMapper.selectById(roleId) == null) {
            throw new BusinessException("请选择有效角色");
        }
        if (!"ALL".equals(scope) && !"DEPT".equals(scope)) {
            throw new BusinessException("请设置数据范围（全校/本院系）");
        }
        if ("DEPT".equals(scope) && deptId == null) {
            throw new BusinessException("数据范围为“本院系”时必须选择所属院系");
        }
        SysUser upd = new SysUser();
        upd.setId(id);
        upd.setRealName(realName);
        upd.setRoleId(roleId);
        upd.setDeptId(deptId);
        upd.setDataScope(scope);
        upd.setMaskEnabled(maskEnabled);
        String pwd = str(body.get("password"));
        if (pwd != null && !pwd.isEmpty()) {
            if (pwd.length() < 6) {
                throw new BusinessException("口令长度不能少于6位");
            }
            upd.setPassword(passwordEncoder.encode(pwd));
        }
        userMapper.updateById(upd);
        if (pwd != null && !pwd.isEmpty()) {
            userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                    .eq(SysUser::getId, id)
                    .set(SysUser::getFailCount, 0)
                    .set(SysUser::getLockUntil, null));
        }

        if (!roleId.equals(old.getRoleId())) {
            operationLogService.log("PERM_CHANGE", "用户管理",
                    "账号 " + old.getUsername() + " 角色由ID=" + old.getRoleId() + " 变更为ID=" + roleId);
        }
        boolean scopeChanged = !scope.equals(old.getDataScope())
                || !java.util.Objects.equals(deptId, old.getDeptId())
                || !java.util.Objects.equals(maskEnabled, old.getMaskEnabled());
        if (scopeChanged) {
            operationLogService.log("SCOPE_CHANGE", "用户管理",
                    "账号 " + old.getUsername() + " 数据范围/脱敏设置变更：原[" + old.getDataScope() + ",院系ID=" + old.getDeptId()
                            + ",脱敏=" + old.getMaskEnabled() + "] → 新[" + scope + ",院系ID=" + deptId + ",脱敏=" + maskEnabled + "]");
        }
        if (pwd != null && !pwd.isEmpty()) {
            sessionService.removeByUserId(id);
            operationLogService.log("PERM_CHANGE", "用户管理", "重置账号 " + old.getUsername() + " 口令");
        }
        return Result.ok();
    }

    @PutMapping("/{id}/status")
    @RequirePerm("system:user:edit")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        SysUser old = userMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("账号不存在");
        }
        Integer status = body.get("status") == null ? null : Integer.parseInt(String.valueOf(body.get("status")));
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException("状态参数错误");
        }
        if (status == 0 && id.equals(AuthContext.get().getUserId())) {
            throw new BusinessException("不能停用当前登录账号");
        }
        LambdaUpdateWrapper<SysUser> uw = new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getStatus, status);
        if (status == 1) {
            uw.set(SysUser::getFailCount, 0).set(SysUser::getLockUntil, null);
        }
        userMapper.update(null, uw);
        if (status == 0) {
            sessionService.removeByUserId(id);
        }
        operationLogService.log("PERM_CHANGE", "用户管理",
                (status == 1 ? "启用" : "停用") + "账号 " + old.getUsername());
        return Result.ok();
    }

    @PutMapping("/{id}/reset-password")
    @RequirePerm("system:user:edit")
    public Result<Void> resetPassword(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        SysUser old = userMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("账号不存在");
        }
        String password = str(body.get("password"));
        if (password == null || password.length() < 6) {
            throw new BusinessException("口令长度不能少于6位");
        }
        SysUser upd = new SysUser();
        upd.setId(id);
        upd.setPassword(passwordEncoder.encode(password));
        upd.setFailCount(0);
        userMapper.updateById(upd);
        userMapper.update(null, new LambdaUpdateWrapper<SysUser>()
                .eq(SysUser::getId, id)
                .set(SysUser::getFailCount, 0)
                .set(SysUser::getLockUntil, null));
        sessionService.removeByUserId(id);
        operationLogService.log("PERM_CHANGE", "用户管理", "重置账号 " + old.getUsername() + " 口令");
        return Result.ok();
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o).trim();
    }

    private static Long lng(Object o) {
        if (o == null || String.valueOf(o).trim().isEmpty() || "null".equals(String.valueOf(o))) {
            return null;
        }
        return Long.valueOf(String.valueOf(o));
    }
}
