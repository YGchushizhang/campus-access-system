package com.campus.access.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.access.common.PermCatalog;
import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.entity.AccessPoint;
import com.campus.access.entity.Building;
import com.campus.access.entity.Campus;
import com.campus.access.entity.Person;
import com.campus.access.entity.SysDepartment;
import com.campus.access.mapper.AccessPointMapper;
import com.campus.access.mapper.BuildingMapper;
import com.campus.access.mapper.CampusMapper;
import com.campus.access.mapper.PersonMapper;
import com.campus.access.mapper.SysDepartmentMapper;
import com.campus.access.security.UserSession;
import com.campus.access.service.AccessGuard;
import com.campus.access.service.DictService;
import com.campus.access.service.ParamService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/meta")
@RequiredArgsConstructor
public class MetaController {

    private final SysDepartmentMapper deptMapper;
    private final CampusMapper campusMapper;
    private final BuildingMapper buildingMapper;
    private final AccessPointMapper pointMapper;
    private final PersonMapper personMapper;
    private final DictService dictService;
    private final ParamService paramService;
    private final AccessGuard accessGuard;

    @GetMapping("/options")
    public Result<Map<String, Object>> options() {
        Map<String, Object> data = new LinkedHashMap<>();
        List<SysDepartment> depts = deptMapper.selectList(new LambdaQueryWrapper<SysDepartment>().orderByAsc(SysDepartment::getId));
        List<Campus> campuses = campusMapper.selectList(new LambdaQueryWrapper<Campus>().orderByAsc(Campus::getSort).orderByAsc(Campus::getId));
        List<Building> buildings = buildingMapper.selectList(new LambdaQueryWrapper<Building>().orderByAsc(Building::getCampusId).orderByAsc(Building::getSort));
        List<AccessPoint> points = pointMapper.selectList(new LambdaQueryWrapper<AccessPoint>().orderByAsc(AccessPoint::getId));

        Map<Long, String> campusNames = new HashMap<>();
        for (Campus c : campuses) {
            campusNames.put(c.getId(), c.getCampusName());
        }
        Map<Long, Building> buildingMap = new HashMap<>();
        for (Building b : buildings) {
            b.setCampusName(campusNames.get(b.getCampusId()));
            buildingMap.put(b.getId(), b);
        }
        for (AccessPoint p : points) {
            Building b = buildingMap.get(p.getBuildingId());
            if (b != null) {
                p.setBuildingName(b.getBuildingName());
                p.setCampusId(b.getCampusId());
                p.setCampusName(b.getCampusName());
            }
        }
        data.put("depts", depts);
        data.put("campuses", campuses);
        data.put("buildings", buildings);
        data.put("points", points);

        Map<String, Object> dicts = new LinkedHashMap<>();
        String[] dictCodes = {"person_type", "pass_mode", "direction", "pass_result", "fail_reason", "point_type", "anomaly_type", "handle_type", "comm_type"};
        for (String code : dictCodes) {
            dicts.put(code, dictService.enabledItems(code));
        }
        data.put("dicts", dicts);

        Map<String, Object> params = new LinkedHashMap<>();
        params.put("defaultQueryDays", paramService.getInt("default_query_days", 7));
        params.put("maxQueryDays", paramService.getInt("max_query_days", 90));
        params.put("traceMaxDays", paramService.getInt("trace_max_days", 31));
        params.put("statsMaxDays", paramService.getInt("stats_max_days", 365));
        params.put("exportSyncThreshold", paramService.getInt("export_sync_threshold", 10000));
        params.put("heartbeatOnlineMinutes", paramService.getInt("heartbeat_online_minutes", 5));
        params.put("reconcileGapMinutes", paramService.getInt("reconcile_gap_minutes", 30));
        data.put("params", params);
        return Result.ok(data);
    }

    @GetMapping("/persons")
    @RequirePerm({"trace:view", "ingest:view", "base:person"})
    public Result<List<Map<String, Object>>> searchPersons(@RequestParam(required = false) String keyword,
                                                           @RequestParam(defaultValue = "20") int limit) {
        UserSession session = accessGuard.current();
        LambdaQueryWrapper<Person> w = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.trim().isEmpty()) {
            String k = keyword.trim();
            w.and(q -> q.like(Person::getName, k).or().like(Person::getStudentNo, k)
                    .or().like(Person::getStaffNo, k).or().like(Person::getCardNo, k).or().like(Person::getIdCard, k));
        }
        if (!session.isAllScope()) {
            if (session.getDeptId() == null) {
                return Result.ok(new ArrayList<>());
            }
            w.eq(Person::getDeptId, session.getDeptId());
        }
        w.orderByDesc(Person::getStatus).orderByAsc(Person::getId).last("LIMIT " + Math.min(Math.max(limit, 1), 50));
        List<Person> persons = personMapper.selectList(w);
        Map<Long, SysDepartment> deptMap = new HashMap<>();
        for (SysDepartment d : deptMapper.selectList(null)) {
            deptMap.put(d.getId(), d);
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (Person p : persons) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", p.getId());
            m.put("name", p.getName());
            m.put("personType", p.getPersonType());
            String personNo = p.getStudentNo() != null ? p.getStudentNo()
                    : (p.getStaffNo() != null ? p.getStaffNo() : p.getIdCard());
            if (session.isMaskEnabled() && personNo != null && personNo.equals(p.getIdCard())) {
                personNo = com.campus.access.common.MaskUtil.mask(personNo);
            }
            m.put("personNo", personNo);
            m.put("cardNo", p.getCardNo());
            m.put("deptId", p.getDeptId());
            SysDepartment d = p.getDeptId() == null ? null : deptMap.get(p.getDeptId());
            m.put("deptName", d == null ? null : d.getDeptName());
            m.put("status", p.getStatus());
            list.add(m);
        }
        return Result.ok(list);
    }

    @GetMapping("/permissions")
    @RequirePerm({"system:role", "system:user"})
    public Result<List<Map<String, Object>>> permissions() {
        return Result.ok(PermCatalog.tree());
    }
}
