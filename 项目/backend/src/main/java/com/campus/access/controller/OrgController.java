package com.campus.access.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.access.common.BusinessException;
import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.entity.AccessDevice;
import com.campus.access.entity.AccessPoint;
import com.campus.access.entity.Building;
import com.campus.access.entity.Campus;
import com.campus.access.entity.PassRecord;
import com.campus.access.entity.Person;
import com.campus.access.entity.SysDepartment;
import com.campus.access.entity.SysUser;
import com.campus.access.mapper.AccessDeviceMapper;
import com.campus.access.mapper.AccessPointMapper;
import com.campus.access.mapper.BuildingMapper;
import com.campus.access.mapper.CampusMapper;
import com.campus.access.mapper.PassRecordMapper;
import com.campus.access.mapper.PersonMapper;
import com.campus.access.mapper.SysDepartmentMapper;
import com.campus.access.mapper.SysUserMapper;
import com.campus.access.service.DictService;
import com.campus.access.service.OperationLogService;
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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/org")
@RequiredArgsConstructor
public class OrgController {

    private final SysDepartmentMapper deptMapper;
    private final CampusMapper campusMapper;
    private final BuildingMapper buildingMapper;
    private final AccessPointMapper pointMapper;
    private final AccessDeviceMapper deviceMapper;
    private final PersonMapper personMapper;
    private final PassRecordMapper passRecordMapper;
    private final SysUserMapper userMapper;
    private final DictService dictService;
    private final OperationLogService operationLogService;

    // ---------------- 院系 ----------------
    @GetMapping("/depts")
    @RequirePerm("base:point")
    public Result<List<SysDepartment>> depts() {
        return Result.ok(deptMapper.selectList(new LambdaQueryWrapper<SysDepartment>().orderByAsc(SysDepartment::getId)));
    }

    @PostMapping("/depts")
    @RequirePerm("base:point:edit")
    public Result<Void> addDept(@RequestBody SysDepartment body) {
        if (blank(body.getDeptCode()) || blank(body.getDeptName())) {
            throw new BusinessException("院系编码与名称必填");
        }
        if (deptMapper.selectCount(new LambdaQueryWrapper<SysDepartment>().eq(SysDepartment::getDeptCode, body.getDeptCode().trim())) > 0) {
            throw new BusinessException(409, "院系编码重复");
        }
        SysDepartment d = new SysDepartment();
        d.setDeptCode(body.getDeptCode().trim());
        d.setDeptName(body.getDeptName().trim());
        d.setStatus(body.getStatus() == null ? 1 : body.getStatus());
        deptMapper.insert(d);
        operationLogService.log("BASE", "基础信息", "新增院系 " + d.getDeptName());
        return Result.ok();
    }

    @PutMapping("/depts/{id}")
    @RequirePerm("base:point:edit")
    public Result<Void> updateDept(@PathVariable Long id, @RequestBody SysDepartment body) {
        SysDepartment old = deptMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("院系不存在");
        }
        if (blank(body.getDeptCode()) || blank(body.getDeptName())) {
            throw new BusinessException("院系编码与名称必填");
        }
        if (deptMapper.selectCount(new LambdaQueryWrapper<SysDepartment>()
                .eq(SysDepartment::getDeptCode, body.getDeptCode().trim()).ne(SysDepartment::getId, id)) > 0) {
            throw new BusinessException(409, "院系编码重复");
        }
        SysDepartment upd = new SysDepartment();
        upd.setId(id);
        upd.setDeptCode(body.getDeptCode().trim());
        upd.setDeptName(body.getDeptName().trim());
        upd.setStatus(body.getStatus() == null ? old.getStatus() : body.getStatus());
        deptMapper.updateById(upd);
        operationLogService.log("BASE", "基础信息", "修改院系 " + upd.getDeptName());
        return Result.ok();
    }

    @DeleteMapping("/depts/{id}")
    @RequirePerm("base:point:edit")
    public Result<Void> deleteDept(@PathVariable Long id) {
        SysDepartment old = deptMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("院系不存在");
        }
        if (personMapper.selectCount(new LambdaQueryWrapper<Person>().eq(Person::getDeptId, id)) > 0
                || userMapper.selectCount(new LambdaQueryWrapper<SysUser>().eq(SysUser::getDeptId, id)) > 0) {
            throw new BusinessException("该院系已被人员或账号引用，无法删除，仅可停用");
        }
        deptMapper.deleteById(id);
        operationLogService.log("BASE", "基础信息", "删除院系 " + old.getDeptName());
        return Result.ok();
    }

    // ---------------- 校区 ----------------
    @GetMapping("/campuses")
    @RequirePerm({"base:point", "base:device"})
    public Result<List<Campus>> campuses() {
        return Result.ok(campusMapper.selectList(new LambdaQueryWrapper<Campus>().orderByAsc(Campus::getSort).orderByAsc(Campus::getId)));
    }

    @PostMapping("/campuses")
    @RequirePerm("base:point:edit")
    public Result<Void> addCampus(@RequestBody Campus body) {
        if (blank(body.getCampusCode()) || blank(body.getCampusName())) {
            throw new BusinessException("校区编码与名称必填");
        }
        if (campusMapper.selectCount(new LambdaQueryWrapper<Campus>().eq(Campus::getCampusCode, body.getCampusCode().trim())) > 0) {
            throw new BusinessException(409, "校区编码重复");
        }
        Campus c = new Campus();
        c.setCampusCode(body.getCampusCode().trim());
        c.setCampusName(body.getCampusName().trim());
        c.setStatus(body.getStatus() == null ? 1 : body.getStatus());
        c.setSort(body.getSort() == null ? 0 : body.getSort());
        campusMapper.insert(c);
        operationLogService.log("BASE", "基础信息", "新增校区 " + c.getCampusName());
        return Result.ok();
    }

    @PutMapping("/campuses/{id}")
    @RequirePerm("base:point:edit")
    public Result<Void> updateCampus(@PathVariable Long id, @RequestBody Campus body) {
        Campus old = campusMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("校区不存在");
        }
        if (blank(body.getCampusCode()) || blank(body.getCampusName())) {
            throw new BusinessException("校区编码与名称必填");
        }
        if (campusMapper.selectCount(new LambdaQueryWrapper<Campus>()
                .eq(Campus::getCampusCode, body.getCampusCode().trim()).ne(Campus::getId, id)) > 0) {
            throw new BusinessException(409, "校区编码重复");
        }
        Campus upd = new Campus();
        upd.setId(id);
        upd.setCampusCode(body.getCampusCode().trim());
        upd.setCampusName(body.getCampusName().trim());
        upd.setStatus(body.getStatus() == null ? old.getStatus() : body.getStatus());
        upd.setSort(body.getSort() == null ? old.getSort() : body.getSort());
        campusMapper.updateById(upd);
        operationLogService.log("BASE", "基础信息", "修改校区 " + upd.getCampusName());
        return Result.ok();
    }

    @DeleteMapping("/campuses/{id}")
    @RequirePerm("base:point:edit")
    public Result<Void> deleteCampus(@PathVariable Long id) {
        Campus old = campusMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("校区不存在");
        }
        if (buildingMapper.selectCount(new LambdaQueryWrapper<Building>().eq(Building::getCampusId, id)) > 0) {
            throw new BusinessException("该校区下存在楼宇，无法删除");
        }
        campusMapper.deleteById(id);
        operationLogService.log("BASE", "基础信息", "删除校区 " + old.getCampusName());
        return Result.ok();
    }

    // ---------------- 楼宇 ----------------
    @GetMapping("/buildings")
    @RequirePerm({"base:point", "base:device"})
    public Result<List<Building>> buildings() {
        List<Building> list = buildingMapper.selectList(new LambdaQueryWrapper<Building>().orderByAsc(Building::getCampusId).orderByAsc(Building::getSort));
        Map<Long, Campus> map = campusMap();
        for (Building b : list) {
            Campus c = map.get(b.getCampusId());
            b.setCampusName(c == null ? null : c.getCampusName());
        }
        return Result.ok(list);
    }

    @PostMapping("/buildings")
    @RequirePerm("base:point:edit")
    public Result<Void> addBuilding(@RequestBody Building body) {
        if (blank(body.getBuildingCode()) || blank(body.getBuildingName())) {
            throw new BusinessException("楼宇编码与名称必填");
        }
        if (body.getCampusId() == null || campusMapper.selectById(body.getCampusId()) == null) {
            throw new BusinessException("所属校区不存在");
        }
        if (buildingMapper.selectCount(new LambdaQueryWrapper<Building>().eq(Building::getBuildingCode, body.getBuildingCode().trim())) > 0) {
            throw new BusinessException(409, "楼宇编码重复");
        }
        Building b = new Building();
        b.setBuildingCode(body.getBuildingCode().trim());
        b.setBuildingName(body.getBuildingName().trim());
        b.setCampusId(body.getCampusId());
        b.setStatus(body.getStatus() == null ? 1 : body.getStatus());
        b.setSort(body.getSort() == null ? 0 : body.getSort());
        buildingMapper.insert(b);
        operationLogService.log("BASE", "基础信息", "新增楼宇 " + b.getBuildingName());
        return Result.ok();
    }

    @PutMapping("/buildings/{id}")
    @RequirePerm("base:point:edit")
    public Result<Void> updateBuilding(@PathVariable Long id, @RequestBody Building body) {
        Building old = buildingMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("楼宇不存在");
        }
        if (blank(body.getBuildingCode()) || blank(body.getBuildingName())) {
            throw new BusinessException("楼宇编码与名称必填");
        }
        if (body.getCampusId() == null || campusMapper.selectById(body.getCampusId()) == null) {
            throw new BusinessException("所属校区不存在");
        }
        if (buildingMapper.selectCount(new LambdaQueryWrapper<Building>()
                .eq(Building::getBuildingCode, body.getBuildingCode().trim()).ne(Building::getId, id)) > 0) {
            throw new BusinessException(409, "楼宇编码重复");
        }
        Building upd = new Building();
        upd.setId(id);
        upd.setBuildingCode(body.getBuildingCode().trim());
        upd.setBuildingName(body.getBuildingName().trim());
        upd.setCampusId(body.getCampusId());
        upd.setStatus(body.getStatus() == null ? old.getStatus() : body.getStatus());
        upd.setSort(body.getSort() == null ? old.getSort() : body.getSort());
        buildingMapper.updateById(upd);
        operationLogService.log("BASE", "基础信息", "修改楼宇 " + upd.getBuildingName());
        return Result.ok();
    }

    @DeleteMapping("/buildings/{id}")
    @RequirePerm("base:point:edit")
    public Result<Void> deleteBuilding(@PathVariable Long id) {
        Building old = buildingMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("楼宇不存在");
        }
        if (pointMapper.selectCount(new LambdaQueryWrapper<AccessPoint>().eq(AccessPoint::getBuildingId, id)) > 0) {
            throw new BusinessException("该楼宇下存在门禁点位，无法删除");
        }
        buildingMapper.deleteById(id);
        operationLogService.log("BASE", "基础信息", "删除楼宇 " + old.getBuildingName());
        return Result.ok();
    }

    // ---------------- 门禁点位 ----------------
    @GetMapping("/points")
    @RequirePerm({"base:point", "base:device"})
    public Result<List<AccessPoint>> points() {
        List<AccessPoint> list = pointMapper.selectList(new LambdaQueryWrapper<AccessPoint>().orderByAsc(AccessPoint::getId));
        Map<Long, Building> bmap = new HashMap<>();
        for (Building b : buildingMapper.selectList(null)) {
            bmap.put(b.getId(), b);
        }
        Map<Long, Campus> cmap = campusMap();
        for (AccessPoint p : list) {
            Building b = bmap.get(p.getBuildingId());
            if (b != null) {
                p.setBuildingName(b.getBuildingName());
                p.setCampusId(b.getCampusId());
                Campus c = cmap.get(b.getCampusId());
                p.setCampusName(c == null ? null : c.getCampusName());
            }
        }
        return Result.ok(list);
    }

    @PostMapping("/points")
    @RequirePerm("base:point:edit")
    public Result<Void> addPoint(@RequestBody AccessPoint body) {
        validatePoint(body);
        if (pointMapper.selectCount(new LambdaQueryWrapper<AccessPoint>().eq(AccessPoint::getPointCode, body.getPointCode().trim())) > 0) {
            throw new BusinessException(409, "点位编码重复");
        }
        AccessPoint p = new AccessPoint();
        p.setPointCode(body.getPointCode().trim());
        p.setPointName(body.getPointName().trim());
        p.setBuildingId(body.getBuildingId());
        p.setPointType(body.getPointType());
        p.setStatus(body.getStatus() == null ? 1 : body.getStatus());
        pointMapper.insert(p);
        operationLogService.log("BASE", "基础信息", "新增门禁点位 " + p.getPointName());
        return Result.ok();
    }

    @PutMapping("/points/{id}")
    @RequirePerm("base:point:edit")
    public Result<Void> updatePoint(@PathVariable Long id, @RequestBody AccessPoint body) {
        AccessPoint old = pointMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("点位不存在");
        }
        validatePoint(body);
        if (pointMapper.selectCount(new LambdaQueryWrapper<AccessPoint>()
                .eq(AccessPoint::getPointCode, body.getPointCode().trim()).ne(AccessPoint::getId, id)) > 0) {
            throw new BusinessException(409, "点位编码重复");
        }
        AccessPoint upd = new AccessPoint();
        upd.setId(id);
        upd.setPointCode(body.getPointCode().trim());
        upd.setPointName(body.getPointName().trim());
        upd.setBuildingId(body.getBuildingId());
        upd.setPointType(body.getPointType());
        upd.setStatus(body.getStatus() == null ? old.getStatus() : body.getStatus());
        pointMapper.updateById(upd);
        operationLogService.log("BASE", "基础信息", "修改门禁点位 " + upd.getPointName());
        return Result.ok();
    }

    private void validatePoint(AccessPoint body) {
        if (blank(body.getPointCode()) || blank(body.getPointName())) {
            throw new BusinessException("点位编码与名称必填");
        }
        if (body.getBuildingId() == null || buildingMapper.selectById(body.getBuildingId()) == null) {
            throw new BusinessException("所属楼宇不存在");
        }
        if (dictService.resolve("point_type", body.getPointType()) == null) {
            throw new BusinessException("点位类型不合法");
        }
        body.setPointType(dictService.resolve("point_type", body.getPointType()));
    }

    @DeleteMapping("/points/{id}")
    @RequirePerm("base:point:edit")
    public Result<Void> deletePoint(@PathVariable Long id) {
        AccessPoint old = pointMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("点位不存在");
        }
        long recordCount = passRecordMapper.selectCount(new LambdaQueryWrapper<PassRecord>().eq(PassRecord::getPointId, id));
        if (recordCount > 0) {
            throw new BusinessException("该点位已存在 " + recordCount + " 条通行记录，不得删除，仅可停用");
        }
        if (deviceMapper.selectCount(new LambdaQueryWrapper<AccessDevice>().eq(AccessDevice::getPointId, id)) > 0) {
            throw new BusinessException("该点位下存在门禁设备，无法删除，仅可停用");
        }
        pointMapper.deleteById(id);
        operationLogService.log("BASE", "基础信息", "删除门禁点位 " + old.getPointName());
        return Result.ok();
    }

    private Map<Long, Campus> campusMap() {
        Map<Long, Campus> map = new HashMap<>();
        for (Campus c : campusMapper.selectList(null)) {
            map.put(c.getId(), c);
        }
        return map;
    }

    private static boolean blank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
