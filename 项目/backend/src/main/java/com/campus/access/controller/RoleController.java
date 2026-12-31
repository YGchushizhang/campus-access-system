package com.campus.access.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.access.common.BusinessException;
import com.campus.access.common.PermCatalog;
import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.entity.SysRole;
import com.campus.access.entity.SysRolePermission;
import com.campus.access.entity.SysUser;
import com.campus.access.mapper.SysRoleMapper;
import com.campus.access.mapper.SysRolePermissionMapper;
import com.campus.access.mapper.SysUserMapper;
import com.campus.access.service.OperationLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/roles")
@RequiredArgsConstructor
public class RoleController {

    private final SysRoleMapper roleMapper;
    private final SysRolePermissionMapper rolePermMapper;
    private final SysUserMapper userMapper;
    private final OperationLogService operationLogService;

    @GetMapping
    @RequirePerm({"system:role", "system:user", "system:log"})
    public Result<List<Map<String, Object>>> list() {
        List<SysRole> roles = roleMapper.selectList(new LambdaQueryWrapper<SysRole>().orderByAsc(SysRole::getId));
        List<Map<String, Object>> list = new ArrayList<>();
        for (SysRole r : roles) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", r.getId());
            m.put("roleCode", r.getRoleCode());
            m.put("roleName", r.getRoleName());
            m.put("description", r.getDescription());
            m.put("builtin", r.getBuiltin());
            m.put("status", r.getStatus());
            m.put("createdAt", r.getCreatedAt());
            m.put("permCount", rolePermMapper.selectCount(
                    new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, r.getId())));
            m.put("userCount", userMapper.selectCount(
                    new LambdaQueryWrapper<SysUser>().eq(SysUser::getRoleId, r.getId())));
            list.add(m);
        }
        return Result.ok(list);
    }

    @GetMapping("/{id}/permissions")
    @RequirePerm("system:role")
    public Result<List<String>> permissions(@PathVariable Long id) {
        List<SysRolePermission> rps = rolePermMapper.selectList(
                new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, id));
        List<String> codes = new ArrayList<>();
        for (SysRolePermission rp : rps) {
            codes.add(rp.getPermCode());
        }
        return Result.ok(codes);
    }

    @PostMapping
    @Transactional
    @RequirePerm("system:role:edit")
    public Result<Void> create(@RequestBody Map<String, Object> body) {
        String roleCode = str(body.get("roleCode"));
        String roleName = str(body.get("roleName"));
        String description = str(body.get("description"));
        if (roleCode == null || !roleCode.matches("[A-Za-z0-9_]{2,32}")) {
            throw new BusinessException("角色编码应为2-32位字母、数字或下划线");
        }
        if (roleName == null || roleName.isEmpty()) {
            throw new BusinessException("角色名称不能为空");
        }
        if (roleMapper.selectCount(new LambdaQueryWrapper<SysRole>().eq(SysRole::getRoleCode, roleCode)) > 0) {
            throw new BusinessException(409, "角色编码已存在");
        }
        SysRole role = new SysRole();
        role.setRoleCode(roleCode);
        role.setRoleName(roleName);
        role.setDescription(description);
        role.setBuiltin(0);
        role.setStatus(1);
        roleMapper.insert(role);
        savePermissions(role.getId(), extractPerms(body.get("perms")));
        operationLogService.log("PERM_CHANGE", "角色管理", "新建角色 " + roleName + "(" + roleCode + ")并配置功能权限");
        return Result.ok();
    }

    @PutMapping("/{id}")
    @Transactional
    @RequirePerm("system:role:edit")
    public Result<Void> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        SysRole old = roleMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("角色不存在");
        }
        String roleName = str(body.get("roleName"));
        if (roleName == null || roleName.isEmpty()) {
            throw new BusinessException("角色名称不能为空");
        }
        SysRole upd = new SysRole();
        upd.setId(id);
        upd.setRoleName(roleName);
        upd.setDescription(str(body.get("description")));
        roleMapper.updateById(upd);
        if (body.containsKey("perms")) {
            savePermissions(id, extractPerms(body.get("perms")));
            operationLogService.log("PERM_CHANGE", "角色管理",
                    "修改角色 " + old.getRoleName() + " 的功能权限（共 " + extractPerms(body.get("perms")).size() + " 项）");
        } else {
            operationLogService.log("PERM_CHANGE", "角色管理", "修改角色 " + old.getRoleName() + " 基本信息");
        }
        return Result.ok();
    }

    @PutMapping("/{id}/permissions")
    @Transactional
    @RequirePerm("system:role:edit")
    public Result<Void> updatePermissions(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        SysRole old = roleMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("角色不存在");
        }
        List<String> perms = extractPerms(body.get("perms"));
        savePermissions(id, perms);
        operationLogService.log("PERM_CHANGE", "角色管理",
                "修改角色 " + old.getRoleName() + " 的菜单与按钮权限（共 " + perms.size() + " 项）");
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @Transactional
    @RequirePerm("system:role:edit")
    public Result<Void> delete(@PathVariable Long id) {
        SysRole old = roleMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("角色不存在");
        }
        if (old.getBuiltin() != null && old.getBuiltin() == 1) {
            throw new BusinessException("内置角色不可删除");
        }
        if (userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getRoleId, id)) > 0) {
            throw new BusinessException("该角色下仍有账号，无法删除");
        }
        rolePermMapper.delete(new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, id));
        roleMapper.deleteById(id);
        operationLogService.log("PERM_CHANGE", "角色管理", "删除角色 " + old.getRoleName());
        return Result.ok();
    }

    private void savePermissions(Long roleId, List<String> perms) {
        Set<String> valid = PermCatalog.allCodes();
        Set<String> distinct = new HashSet<>();
        for (String p : perms) {
            if (!valid.contains(p)) {
                throw new BusinessException("存在无效权限编码：" + p);
            }
            distinct.add(p);
        }
        rolePermMapper.delete(new LambdaQueryWrapper<SysRolePermission>().eq(SysRolePermission::getRoleId, roleId));
        for (String p : distinct) {
            SysRolePermission rp = new SysRolePermission();
            rp.setRoleId(roleId);
            rp.setPermCode(p);
            rolePermMapper.insert(rp);
        }
    }

    @SuppressWarnings("unchecked")
    private List<String> extractPerms(Object obj) {
        List<String> list = new ArrayList<>();
        if (obj instanceof List<?> l) {
            for (Object o : l) {
                if (o != null) {
                    list.add(String.valueOf(o));
                }
            }
        }
        return list;
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o).trim();
    }
}
