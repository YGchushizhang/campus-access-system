package com.campus.access.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.campus.access.common.BusinessException;
import com.campus.access.common.OpLog;
import com.campus.access.common.PageResult;
import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.entity.Person;
import com.campus.access.entity.SysDepartment;
import com.campus.access.mapper.PersonMapper;
import com.campus.access.mapper.SysDepartmentMapper;
import com.campus.access.service.AccessGuard;
import com.campus.access.service.DictService;
import com.campus.access.service.ExcelService;
import com.campus.access.service.ImportService;
import com.campus.access.service.OperationLogService;
import com.campus.access.service.PersonService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/persons")
@RequiredArgsConstructor
public class PersonController {

    private final PersonMapper personMapper;
    private final com.campus.access.mapper.PassRecordMapper passRecordMapper;
    private final SysDepartmentMapper deptMapper;
    private final DictService dictService;
    private final PersonService personService;
    private final ImportService importService;
    private final ExcelService excelService;
    private final AccessGuard accessGuard;
    private final OperationLogService operationLogService;

    @GetMapping
    @RequirePerm("base:person")
    public Result<PageResult<Person>> list(@RequestParam(defaultValue = "1") long page,
                                           @RequestParam(defaultValue = "10") long size,
                                           @RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String personType,
                                           @RequestParam(required = false) Long deptId,
                                           @RequestParam(required = false) Integer status) {
        Long effectiveDept = accessGuard.effectiveDeptId(deptId, "查询人员列表");
        LambdaQueryWrapper<Person> w = buildWrapper(keyword, personType, effectiveDept, status);
        Page<Person> p = personMapper.selectPage(new Page<>(page, Math.min(size, 100)), w);
        Map<Long, SysDepartment> deptMap = deptMap();
        for (Person person : p.getRecords()) {
            enrich(person, deptMap);
            accessGuard.maskPerson(person);
        }
        return Result.ok(new PageResult<>(p.getRecords(), p.getTotal(), p.getCurrent(), p.getSize()));
    }

    @PostMapping
    @RequirePerm("base:person:edit")
    public Result<Void> create(@RequestBody Person body) {
        Person p = normalize(body);
        validate(p, null);
        p.setId(null);
        personMapper.insert(p);
        operationLogService.log("PERSON_CHANGE", "人员信息", "新增人员 " + p.getName());
        return Result.ok();
    }

    @PutMapping("/{id}")
    @RequirePerm("base:person:edit")
    public Result<Void> update(@PathVariable Long id, @RequestBody Person body) {
        Person old = personMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("人员不存在");
        }
        Person p = normalize(body);
        if (isBlank(p.getStudentNo())) p.setStudentNo(old.getStudentNo());
        if (isBlank(p.getStaffNo())) p.setStaffNo(old.getStaffNo());
        if (isBlank(p.getIdCard())) p.setIdCard(old.getIdCard());
        if (isBlank(p.getPhone())) p.setPhone(old.getPhone());
        if (isBlank(p.getCardNo())) p.setCardNo(old.getCardNo());
        validate(p, id);
        p.setId(id);
        if (p.getStatus() == null) {
            p.setStatus(old.getStatus());
        }
        personMapper.updateById(p);
        // 同步更新通行记录中的冗余字段
        updateRecordRedundancy(id, p);
        operationLogService.log("PERSON_CHANGE", "人员信息", "修改人员 " + p.getName());
        return Result.ok();
    }

    private void updateRecordRedundancy(Long personId, Person p) {
        com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<com.campus.access.entity.PassRecord> uw =
                new com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<>();
        uw.eq(com.campus.access.entity.PassRecord::getPersonId, personId)
                .set(com.campus.access.entity.PassRecord::getPersonName, p.getName())
                .set(com.campus.access.entity.PassRecord::getDeptId, p.getDeptId());
        passRecordMapper.update(null, uw);
    }

    @PutMapping("/{id}/status")
    @RequirePerm("base:person:edit")
    public Result<Void> updateStatus(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Person old = personMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("人员不存在");
        }
        Integer status = body.get("status") == null ? null : Integer.parseInt(String.valueOf(body.get("status")));
        if (status == null || (status != 0 && status != 1)) {
            throw new BusinessException("状态参数错误");
        }
        if (status == 1) {
            String conflict = personService.findConflict(old, id);
            if (conflict != null) {
                throw new BusinessException(409, conflict);
            }
        }
        Person upd = new Person();
        upd.setId(id);
        upd.setStatus(status);
        personMapper.updateById(upd);
        operationLogService.log("PERSON_CHANGE", "人员信息", (status == 1 ? "启用" : "停用") + "人员 " + old.getName());
        return Result.ok();
    }

    @GetMapping("/import/template")
    @RequirePerm("base:person:import")
    public void template(HttpServletResponse response) {
        List<List<String>> head = ExcelService.head("姓名", "人员类别(学生/教职工/访客)", "学号", "工号", "证件号", "手机号",
                "门禁卡号", "院系编码(CS/EE/ME/EM/FL/PE)", "有效期起(yyyy-MM-dd)", "有效期止(yyyy-MM-dd)");
        excelService.writeToResponse(response, "人员导入模板.xlsx",
                new ExcelService.SheetData("人员导入模板", head, new ArrayList<>()));
    }

    @PostMapping("/import/precheck")
    @RequirePerm("base:person:import")
    public Result<Map<String, Object>> precheck(@RequestParam("file") MultipartFile file) {
        return Result.ok(importService.precheckPersons(file));
    }

    @PostMapping("/import/confirm")
    @RequirePerm("base:person:import")
    public Result<Map<String, Object>> confirm(@RequestBody Map<String, Object> body) {
        String batchId = body.get("batchId") == null ? null : String.valueOf(body.get("batchId"));
        if (batchId == null || batchId.isEmpty()) {
            throw new BusinessException("批次号缺失");
        }
        return Result.ok(importService.confirmPersons(batchId));
    }

    @GetMapping("/export")
    @RequirePerm("base:person:export")
    @OpLog(type = "PERSON_EXPORT", module = "人员信息", content = "导出人员信息")
    public void export(@RequestParam(required = false) String keyword,
                       @RequestParam(required = false) String personType,
                       @RequestParam(required = false) Long deptId,
                       @RequestParam(required = false) Integer status,
                       HttpServletResponse response) {
        Long effectiveDept = accessGuard.effectiveDeptId(deptId, "导出人员信息");
        List<Person> list = personMapper.selectList(buildWrapper(keyword, personType, effectiveDept, status));
        Map<Long, SysDepartment> deptMap = deptMap();
        List<List<Object>> rows = new ArrayList<>();
        for (Person p : list) {
            enrich(p, deptMap);
            accessGuard.maskPerson(p);
            List<Object> row = new ArrayList<>();
            row.add(p.getName());
            row.add(dictService.name("person_type", p.getPersonType()));
            row.add(p.getStudentNo());
            row.add(p.getStaffNo());
            row.add(p.getIdCard());
            row.add(p.getPhone());
            row.add(p.getCardNo());
            row.add(p.getDeptName());
            row.add(p.getValidFrom() == null ? "" : p.getValidFrom().toString());
            row.add(p.getValidTo() == null ? "" : p.getValidTo().toString());
            row.add(p.getStatus() != null && p.getStatus() == 1 ? "启用" : "停用");
            row.add(p.getPersonNo());
            rows.add(row);
        }
        List<List<String>> head = ExcelService.head("姓名", "人员类别", "学号", "工号", "证件号(脱敏)", "手机号(脱敏)",
                "门禁卡号", "院系", "有效期起", "有效期止", "状态", "人员标识");
        String fileName = "人员信息_" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss")) + ".xlsx";
        excelService.writeToResponse(response, fileName, new ExcelService.SheetData("人员信息", head, rows));
    }

    private LambdaQueryWrapper<Person> buildWrapper(String keyword, String personType, Long deptId, Integer status) {
        LambdaQueryWrapper<Person> w = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.trim().isEmpty()) {
            String k = keyword.trim();
            w.and(q -> q.like(Person::getName, k).or().like(Person::getStudentNo, k)
                    .or().like(Person::getStaffNo, k).or().like(Person::getCardNo, k)
                    .or().like(Person::getIdCard, k).or().like(Person::getPhone, k));
        }
        if (personType != null && !personType.isEmpty()) {
            String code = dictService.resolve("person_type", personType);
            w.eq(Person::getPersonType, code == null ? personType : code);
        }
        if (deptId != null) {
            w.eq(Person::getDeptId, deptId);
        }
        if (status != null) {
            w.eq(Person::getStatus, status);
        }
        w.orderByAsc(Person::getId);
        return w;
    }

    private void validate(Person p, Long selfId) {
        if (p.getName() == null || p.getName().isEmpty()) {
            throw new BusinessException("姓名必填");
        }
        if (p.getName().length() > 32) {
            throw new BusinessException("姓名过长");
        }
        String pt = dictService.resolve("person_type", p.getPersonType());
        if (pt == null) {
            throw new BusinessException("人员类别不合法");
        }
        p.setPersonType(pt);
        if (isBlank(p.getStudentNo()) && isBlank(p.getStaffNo()) && isBlank(p.getIdCard())) {
            throw new BusinessException("学号、工号、证件号至少填写一个");
        }
        if (p.getDeptId() != null && deptMapper.selectById(p.getDeptId()) == null) {
            throw new BusinessException("所属院系不存在");
        }
        if (!isBlank(p.getPhone()) && !p.getPhone().trim().matches("\\d{6,20}")) {
            throw new BusinessException("手机号格式不正确");
        }
        if (!isBlank(p.getIdCard()) && !p.getIdCard().trim().matches("[0-9A-Za-z]{6,32}")) {
            throw new BusinessException("证件号格式不正确");
        }
        if (p.getValidFrom() != null && p.getValidTo() != null && p.getValidFrom().isAfter(p.getValidTo())) {
            throw new BusinessException("有效期起不能晚于有效期止");
        }
        String conflict = personService.findConflict(p, selfId);
        if (conflict != null) {
            throw new BusinessException(409, conflict);
        }
    }

    private Person normalize(Person body) {
        Person p = new Person();
        p.setName(trim(body.getName()));
        p.setPersonType(trim(body.getPersonType()));
        p.setStudentNo(emptyToNull(trim(body.getStudentNo())));
        p.setStaffNo(emptyToNull(trim(body.getStaffNo())));
        p.setIdCard(emptyToNull(trim(body.getIdCard())));
        p.setPhone(emptyToNull(trim(body.getPhone())));
        p.setCardNo(emptyToNull(trim(body.getCardNo())));
        p.setDeptId(body.getDeptId());
        p.setValidFrom(body.getValidFrom());
        p.setValidTo(body.getValidTo());
        p.setStatus(body.getStatus());
        return p;
    }

    private Map<Long, SysDepartment> deptMap() {
        Map<Long, SysDepartment> map = new HashMap<>();
        for (SysDepartment d : deptMapper.selectList(null)) {
            map.put(d.getId(), d);
        }
        return map;
    }

    private void enrich(Person p, Map<Long, SysDepartment> deptMap) {
        SysDepartment d = p.getDeptId() == null ? null : deptMap.get(p.getDeptId());
        p.setDeptName(d == null ? null : d.getDeptName());
        p.setPersonNo(!isBlank(p.getStudentNo()) ? p.getStudentNo()
                : (!isBlank(p.getStaffNo()) ? p.getStaffNo() : (!isBlank(p.getIdCard()) ? p.getIdCard() : p.getCardNo())));
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static String trim(String s) {
        return s == null ? null : s.trim();
    }

    private static String emptyToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }
}
