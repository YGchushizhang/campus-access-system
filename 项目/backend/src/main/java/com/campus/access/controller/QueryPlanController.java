package com.campus.access.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.campus.access.common.BusinessException;
import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.entity.QueryPlan;
import com.campus.access.mapper.QueryPlanMapper;
import com.campus.access.security.UserSession;
import com.campus.access.service.AccessGuard;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/query-plans")
@RequiredArgsConstructor
public class QueryPlanController {

    private static final int MAX_PLANS = 20;

    private final QueryPlanMapper planMapper;
    private final AccessGuard accessGuard;
    private final ObjectMapper objectMapper;

    @GetMapping
    @RequirePerm("record:plan")
    public Result<List<Map<String, Object>>> list() {
        UserSession session = accessGuard.current();
        List<QueryPlan> plans = planMapper.selectList(new LambdaQueryWrapper<QueryPlan>()
                .eq(QueryPlan::getUserId, session.getUserId())
                .orderByDesc(QueryPlan::getIsDefault).orderByDesc(QueryPlan::getUpdatedAt));
        List<Map<String, Object>> list = new ArrayList<>();
        for (QueryPlan p : plans) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("name", p.getName());
            m.put("conditions", parseConditions(p.getConditions()));
            m.put("isDefault", p.getIsDefault());
            m.put("createdAt", p.getCreatedAt());
            m.put("updatedAt", p.getUpdatedAt());
            list.add(m);
        }
        return Result.ok(list);
    }

    @PostMapping
    @RequirePerm("record:plan")
    public Result<QueryPlan> create(@RequestBody Map<String, Object> body) {
        UserSession session = accessGuard.current();
        String name = body.get("name") == null ? null : String.valueOf(body.get("name")).trim();
        if (name == null || name.isEmpty()) {
            throw new BusinessException("方案名称不能为空");
        }
        if (name.length() > 50) {
            throw new BusinessException("方案名称不能超过50个字符");
        }
        long count = planMapper.selectCount(new LambdaQueryWrapper<QueryPlan>().eq(QueryPlan::getUserId, session.getUserId()));
        if (count >= MAX_PLANS) {
            throw new BusinessException("查询方案已达上限（" + MAX_PLANS + "个），请先删除旧方案");
        }
        if (planMapper.selectCount(new LambdaQueryWrapper<QueryPlan>()
                .eq(QueryPlan::getUserId, session.getUserId()).eq(QueryPlan::getName, name)) > 0) {
            throw new BusinessException(409, "方案名称重复，请改名");
        }
        QueryPlan plan = new QueryPlan();
        plan.setUserId(session.getUserId());
        plan.setName(name);
        plan.setConditions(toJson(body.get("conditions")));
        int def = body.get("isDefault") == null ? 0 : Integer.parseInt(String.valueOf(body.get("isDefault")));
        plan.setIsDefault(def == 1 ? 1 : 0);
        if (plan.getIsDefault() == 1) {
            clearDefault(session.getUserId(), null);
        }
        planMapper.insert(plan);
        return Result.ok(plan);
    }

    @PutMapping("/{id}")
    @RequirePerm("record:plan")
    public Result<Void> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        UserSession session = accessGuard.current();
        QueryPlan old = requireOwn(id, session);
        String name = body.get("name") == null ? old.getName() : String.valueOf(body.get("name")).trim();
        if (name.isEmpty() || name.length() > 50) {
            throw new BusinessException("方案名称不能为空且不超过50个字符");
        }
        if (planMapper.selectCount(new LambdaQueryWrapper<QueryPlan>()
                .eq(QueryPlan::getUserId, session.getUserId()).eq(QueryPlan::getName, name).ne(QueryPlan::getId, id)) > 0) {
            throw new BusinessException(409, "方案名称重复，请改名");
        }
        QueryPlan upd = new QueryPlan();
        upd.setId(id);
        upd.setName(name);
        if (body.containsKey("conditions")) {
            upd.setConditions(toJson(body.get("conditions")));
        }
        if (body.containsKey("isDefault")) {
            int def = Integer.parseInt(String.valueOf(body.get("isDefault")));
            upd.setIsDefault(def == 1 ? 1 : 0);
            if (def == 1) {
                clearDefault(session.getUserId(), id);
            }
        }
        planMapper.updateById(upd);
        return Result.ok();
    }

    @PutMapping("/{id}/default")
    @RequirePerm("record:plan")
    public Result<Void> setDefault(@PathVariable Long id) {
        UserSession session = accessGuard.current();
        requireOwn(id, session);
        clearDefault(session.getUserId(), id);
        QueryPlan upd = new QueryPlan();
        upd.setId(id);
        upd.setIsDefault(1);
        planMapper.updateById(upd);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @RequirePerm("record:plan")
    public Result<Void> delete(@PathVariable Long id) {
        UserSession session = accessGuard.current();
        requireOwn(id, session);
        planMapper.deleteById(id);
        return Result.ok();
    }

    private QueryPlan requireOwn(Long id, UserSession session) {
        QueryPlan plan = planMapper.selectById(id);
        if (plan == null) {
            throw new BusinessException(404, "查询方案不存在");
        }
        if (!session.getUserId().equals(plan.getUserId())) {
            throw new BusinessException(403, "无权操作他人的查询方案");
        }
        return plan;
    }

    private void clearDefault(Long userId, Long excludeId) {
        LambdaUpdateWrapper<QueryPlan> w = new LambdaUpdateWrapper<QueryPlan>()
                .eq(QueryPlan::getUserId, userId).set(QueryPlan::getIsDefault, 0);
        if (excludeId != null) {
            w.ne(QueryPlan::getId, excludeId);
        }
        planMapper.update(null, w);
    }

    private String toJson(Object obj) {
        try {
            String json = obj instanceof String s ? s : objectMapper.writeValueAsString(obj == null ? Map.of() : obj);
            objectMapper.readTree(json);
            return json;
        } catch (Exception e) {
            throw new BusinessException("查询条件格式错误");
        }
    }

    private Object parseConditions(String json) {
        try {
            return objectMapper.readValue(json, Object.class);
        } catch (Exception e) {
            return new LinkedHashMap<>();
        }
    }
}
