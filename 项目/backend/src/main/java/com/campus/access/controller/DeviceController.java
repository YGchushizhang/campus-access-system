package com.campus.access.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.access.common.BusinessException;
import com.campus.access.common.PageResult;
import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.entity.AccessDevice;
import com.campus.access.entity.AccessPoint;
import com.campus.access.entity.Building;
import com.campus.access.entity.Campus;
import com.campus.access.entity.PassRecord;
import com.campus.access.mapper.AccessDeviceMapper;
import com.campus.access.mapper.AccessPointMapper;
import com.campus.access.mapper.BuildingMapper;
import com.campus.access.mapper.CampusMapper;
import com.campus.access.mapper.PassRecordMapper;
import com.campus.access.service.DictService;
import com.campus.access.service.OperationLogService;
import com.campus.access.service.ParamService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/devices")
@RequiredArgsConstructor
public class DeviceController {

    private final AccessDeviceMapper deviceMapper;
    private final AccessPointMapper pointMapper;
    private final BuildingMapper buildingMapper;
    private final CampusMapper campusMapper;
    private final PassRecordMapper passRecordMapper;
    private final DictService dictService;
    private final ParamService paramService;
    private final OperationLogService operationLogService;

    @GetMapping
    @RequirePerm({"base:device", "ingest:view"})
    public Result<PageResult<AccessDevice>> list(@RequestParam(defaultValue = "1") long page,
                                                @RequestParam(defaultValue = "10") long size,
                                                @RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) Long pointId,
                                                @RequestParam(required = false) Integer status,
                                                @RequestParam(required = false) Boolean online) {
        LambdaQueryWrapper<AccessDevice> w = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.trim().isEmpty()) {
            String k = keyword.trim();
            w.and(q -> q.like(AccessDevice::getDeviceCode, k).or().like(AccessDevice::getDeviceName, k));
        }
        if (pointId != null) {
            w.eq(AccessDevice::getPointId, pointId);
        }
        if (status != null) {
            w.eq(AccessDevice::getStatus, status);
        }
        w.orderByAsc(AccessDevice::getId);
        List<AccessDevice> all = deviceMapper.selectList(w);
        enrich(all);
        if (online != null) {
            List<AccessDevice> filtered = new ArrayList<>();
            for (AccessDevice d : all) {
                if (online.equals(d.getOnline())) {
                    filtered.add(d);
                }
            }
            all = filtered;
        }
        int from = (int) Math.min(all.size(), Math.max(0, (page - 1) * size));
        int to = (int) Math.min(all.size(), from + Math.min(size, 100));
        return Result.ok(new PageResult<>(all.subList(from, to), all.size(), page, size));
    }

    @PostMapping
    @RequirePerm("base:device:edit")
    public Result<Void> add(@RequestBody AccessDevice body) {
        validate(body, null);
        AccessDevice d = new AccessDevice();
        d.setDeviceCode(body.getDeviceCode().trim());
        d.setDeviceName(body.getDeviceName().trim());
        d.setModel(body.getModel());
        d.setPointId(body.getPointId());
        d.setCommType(dictService.resolve("comm_type", body.getCommType() == null ? "WIRED" : body.getCommType()));
        String cred = body.getCredential();
        d.setCredential(cred == null || cred.trim().isEmpty()
                ? "cred-dev-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12) : cred.trim());
        d.setStatus(body.getStatus() == null ? 1 : body.getStatus());
        deviceMapper.insert(d);
        operationLogService.log("BASE", "设备台账", "登记设备 " + d.getDeviceCode() + "(" + d.getDeviceName() + ")");
        return Result.ok();
    }

    @PutMapping("/{id}")
    @RequirePerm("base:device:edit")
    public Result<Void> update(@PathVariable Long id, @RequestBody AccessDevice body) {
        AccessDevice old = deviceMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("设备不存在");
        }
        validate(body, id);
        AccessDevice upd = new AccessDevice();
        upd.setId(id);
        upd.setDeviceCode(body.getDeviceCode().trim());
        upd.setDeviceName(body.getDeviceName().trim());
        upd.setModel(body.getModel());
        upd.setPointId(body.getPointId());
        upd.setCommType(dictService.resolve("comm_type", body.getCommType() == null ? old.getCommType() : body.getCommType()));
        if (body.getCredential() != null && !body.getCredential().trim().isEmpty()) {
            upd.setCredential(body.getCredential().trim());
        }
        upd.setStatus(body.getStatus() == null ? old.getStatus() : body.getStatus());
        deviceMapper.updateById(upd);
        operationLogService.log("BASE", "设备台账", "修改设备 " + upd.getDeviceCode());
        return Result.ok();
    }

    @PutMapping("/{id}/status")
    @RequirePerm("base:device:edit")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        AccessDevice old = deviceMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("设备不存在");
        }
        Integer status = body.get("status") == null ? null : Integer.parseInt(String.valueOf(body.get("status")));
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException("状态参数错误");
        }
        AccessDevice upd = new AccessDevice();
        upd.setId(id);
        upd.setStatus(status);
        deviceMapper.updateById(upd);
        operationLogService.log("BASE", "设备台账", (status == 1 ? "启用" : "停用") + "设备 " + old.getDeviceCode());
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    @RequirePerm("base:device:edit")
    public Result<Void> delete(@PathVariable Long id) {
        AccessDevice old = deviceMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("设备不存在");
        }
        long cnt = passRecordMapper.selectCount(new LambdaQueryWrapper<PassRecord>().eq(PassRecord::getDeviceId, id));
        if (cnt > 0) {
            throw new BusinessException("该设备已产生 " + cnt + " 条通行记录，无法删除，仅可停用");
        }
        deviceMapper.deleteById(id);
        operationLogService.log("BASE", "设备台账", "删除设备 " + old.getDeviceCode());
        return Result.ok();
    }

    private void validate(AccessDevice body, Long selfId) {
        if (body.getDeviceCode() == null || body.getDeviceCode().trim().isEmpty()) {
            throw new BusinessException("设备编号必填");
        }
        if (body.getDeviceName() == null || body.getDeviceName().trim().isEmpty()) {
            throw new BusinessException("设备名称必填");
        }
        if (body.getPointId() == null || pointMapper.selectById(body.getPointId()) == null) {
            throw new BusinessException("所属点位不存在");
        }
        if (dictService.resolve("comm_type", body.getCommType() == null ? "WIRED" : body.getCommType()) == null) {
            throw new BusinessException("通信方式不合法");
        }
        LambdaQueryWrapper<AccessDevice> w = new LambdaQueryWrapper<AccessDevice>()
                .eq(AccessDevice::getDeviceCode, body.getDeviceCode().trim());
        if (selfId != null) {
            w.ne(AccessDevice::getId, selfId);
        }
        if (deviceMapper.selectCount(w) > 0) {
            throw new BusinessException(409, "设备编号重复：" + body.getDeviceCode().trim());
        }
    }

    private void enrich(List<AccessDevice> list) {
        int minutes = paramService.getInt("heartbeat_online_minutes", 5);
        LocalDateTime onlineAfter = LocalDateTime.now().minusMinutes(minutes);
        Map<Long, AccessPoint> pm = new HashMap<>();
        for (AccessPoint p : pointMapper.selectList(null)) {
            pm.put(p.getId(), p);
        }
        Map<Long, Building> bm = new HashMap<>();
        for (Building b : buildingMapper.selectList(null)) {
            bm.put(b.getId(), b);
        }
        Map<Long, Campus> cm = new HashMap<>();
        for (Campus c : campusMapper.selectList(null)) {
            cm.put(c.getId(), c);
        }
        for (AccessDevice d : list) {
            AccessPoint p = pm.get(d.getPointId());
            if (p != null) {
                d.setPointName(p.getPointName());
                Building b = bm.get(p.getBuildingId());
                if (b != null) {
                    d.setBuildingName(b.getBuildingName());
                    Campus c = cm.get(b.getCampusId());
                    d.setCampusName(c == null ? null : c.getCampusName());
                }
            }
            boolean online = d.getStatus() != null && d.getStatus() == 1
                    && d.getLastReportTime() != null && !d.getLastReportTime().isBefore(onlineAfter);
            d.setOnline(online);
        }
    }
}
