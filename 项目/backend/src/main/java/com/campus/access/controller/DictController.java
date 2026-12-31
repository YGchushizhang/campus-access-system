package com.campus.access.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.access.common.BusinessException;
import com.campus.access.common.RequirePerm;
import com.campus.access.common.Result;
import com.campus.access.entity.AccessDevice;
import com.campus.access.entity.AccessPoint;
import com.campus.access.entity.AnomalyHandleLog;
import com.campus.access.entity.AnomalyRecord;
import com.campus.access.entity.AnomalyRule;
import com.campus.access.entity.PassRecord;
import com.campus.access.entity.Person;
import com.campus.access.entity.SysDict;
import com.campus.access.entity.SysDictItem;
import com.campus.access.entity.SysParam;
import com.campus.access.mapper.AccessDeviceMapper;
import com.campus.access.mapper.AccessPointMapper;
import com.campus.access.mapper.AnomalyHandleLogMapper;
import com.campus.access.mapper.AnomalyRecordMapper;
import com.campus.access.mapper.AnomalyRuleMapper;
import com.campus.access.mapper.PassRecordMapper;
import com.campus.access.mapper.PersonMapper;
import com.campus.access.mapper.SysDictItemMapper;
import com.campus.access.mapper.SysDictMapper;
import com.campus.access.mapper.SysParamMapper;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class DictController {

    private final SysDictMapper dictMapper;
    private final SysDictItemMapper itemMapper;
    private final SysParamMapper paramMapper;
    private final PersonMapper personMapper;
    private final PassRecordMapper passRecordMapper;
    private final AccessPointMapper pointMapper;
    private final AnomalyRecordMapper anomalyRecordMapper;
    private final AnomalyRuleMapper anomalyRuleMapper;
    private final AnomalyHandleLogMapper anomalyHandleLogMapper;
    private final AccessDeviceMapper deviceMapper;
    private final DictService dictService;
    private final ParamService paramService;
    private final OperationLogService operationLogService;

    @GetMapping("/dicts")
    @RequirePerm("base:dict")
    public Result<List<SysDict>> dicts() {
        List<SysDict> dicts = dictMapper.selectList(new LambdaQueryWrapper<SysDict>().orderByAsc(SysDict::getId));
        Map<String, SysDict> map = new HashMap<>();
        for (SysDict d : dicts) {
            d.setItems(new ArrayList<>());
            map.put(d.getDictCode(), d);
        }
        List<SysDictItem> items = itemMapper.selectList(new LambdaQueryWrapper<SysDictItem>()
                .orderByAsc(SysDictItem::getSort).orderByAsc(SysDictItem::getId));
        for (SysDictItem item : items) {
            SysDict d = map.get(item.getDictCode());
            if (d != null) {
                d.getItems().add(item);
            }
        }
        return Result.ok(dicts);
    }

    @PostMapping("/dicts/items")
    @RequirePerm("base:dict:edit")
    public Result<Void> addItem(@RequestBody SysDictItem body) {
        if (body.getDictCode() == null || dictMapper.selectOne(new LambdaQueryWrapper<SysDict>()
                .eq(SysDict::getDictCode, body.getDictCode())) == null) {
            throw new BusinessException("字典类别不存在");
        }
        if (isBlank(body.getItemCode()) || isBlank(body.getItemName())) {
            throw new BusinessException("字典项编码与名称必填");
        }
        if (itemMapper.selectCount(new LambdaQueryWrapper<SysDictItem>()
                .eq(SysDictItem::getDictCode, body.getDictCode()).eq(SysDictItem::getItemCode, body.getItemCode().trim())) > 0) {
            throw new BusinessException(409, "同类别下字典项编码重复");
        }
        SysDictItem item = new SysDictItem();
        item.setDictCode(body.getDictCode());
        item.setItemCode(body.getItemCode().trim());
        item.setItemName(body.getItemName().trim());
        item.setSort(body.getSort() == null ? 0 : body.getSort());
        item.setStatus(body.getStatus() == null ? 1 : body.getStatus());
        item.setRemark(body.getRemark());
        itemMapper.insert(item);
        dictService.refresh();
        operationLogService.log("BASE", "数据字典", "新增字典项 " + item.getDictCode() + "." + item.getItemCode());
        return Result.ok();
    }

    @PutMapping("/dicts/items/{id}")
    @RequirePerm("base:dict:edit")
    public Result<Void> updateItem(@PathVariable Long id, @RequestBody SysDictItem body) {
        SysDictItem old = itemMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("字典项不存在");
        }
        if (!isBlank(body.getDictCode()) && !body.getDictCode().trim().equals(old.getDictCode())) {
            throw new BusinessException("字典归属类别不允许变更");
        }
        if (!isBlank(body.getItemCode()) && !body.getItemCode().trim().equals(old.getItemCode())) {
            throw new BusinessException("字典项编码不允许变更");
        }
        if (isBlank(body.getItemName())) {
            throw new BusinessException("字典项名称必填");
        }
        SysDictItem upd = new SysDictItem();
        upd.setId(id);
        upd.setItemName(body.getItemName().trim());
        upd.setSort(body.getSort() == null ? old.getSort() : body.getSort());
        upd.setStatus(body.getStatus() == null ? old.getStatus() : body.getStatus());
        upd.setRemark(body.getRemark());
        itemMapper.updateById(upd);
        dictService.refresh();
        operationLogService.log("BASE", "数据字典", "修改字典项 " + old.getDictCode() + "." + old.getItemCode());
        return Result.ok();
    }

    @DeleteMapping("/dicts/items/{id}")
    @RequirePerm("base:dict:edit")
    public Result<Void> deleteItem(@PathVariable Long id) {
        SysDictItem old = itemMapper.selectById(id);
        if (old == null) {
            throw new BusinessException("字典项不存在");
        }
        long used = countReference(old.getDictCode(), old.getItemCode());
        if (used > 0) {
            throw new BusinessException("该字典项已被 " + used + " 条记录引用，不得删除，仅可停用");
        }
        itemMapper.deleteById(id);
        dictService.refresh();
        operationLogService.log("BASE", "数据字典", "删除字典项 " + old.getDictCode() + "." + old.getItemCode());
        return Result.ok();
    }

    private long countReference(String dictCode, String code) {
        switch (dictCode) {
            case "person_type":
                return personMapper.selectCount(new LambdaQueryWrapper<Person>().eq(Person::getPersonType, code));
            case "pass_mode":
                return passRecordMapper.selectCount(new LambdaQueryWrapper<PassRecord>().eq(PassRecord::getPassMode, code));
            case "direction":
                return passRecordMapper.selectCount(new LambdaQueryWrapper<PassRecord>().eq(PassRecord::getDirection, code));
            case "pass_result":
                return passRecordMapper.selectCount(new LambdaQueryWrapper<PassRecord>().eq(PassRecord::getPassResult, code));
            case "fail_reason":
                return passRecordMapper.selectCount(new LambdaQueryWrapper<PassRecord>().eq(PassRecord::getFailReason, code));
            case "point_type":
                return pointMapper.selectCount(new LambdaQueryWrapper<AccessPoint>().eq(AccessPoint::getPointType, code));
            case "anomaly_type":
                return anomalyRecordMapper.selectCount(new LambdaQueryWrapper<AnomalyRecord>().eq(AnomalyRecord::getRuleType, code))
                        + anomalyRuleMapper.selectCount(new LambdaQueryWrapper<AnomalyRule>().eq(AnomalyRule::getRuleType, code));
            case "handle_type":
                return anomalyRecordMapper.selectCount(new LambdaQueryWrapper<AnomalyRecord>().eq(AnomalyRecord::getHandleType, code))
                        + anomalyHandleLogMapper.selectCount(new LambdaQueryWrapper<AnomalyHandleLog>().eq(AnomalyHandleLog::getHandleType, code));
            case "comm_type":
                return deviceMapper.selectCount(new LambdaQueryWrapper<AccessDevice>().eq(AccessDevice::getCommType, code));
            default:
                return 0;
        }
    }

    @GetMapping("/params")
    @RequirePerm("base:dict")
    public Result<List<SysParam>> params() {
        return Result.ok(paramMapper.selectList(new LambdaQueryWrapper<SysParam>().orderByAsc(SysParam::getId)));
    }

    @PutMapping("/params/{key}")
    @RequirePerm("base:dict:edit")
    public Result<Void> updateParam(@PathVariable String key, @RequestBody Map<String, Object> body) {
        SysParam old = paramMapper.selectOne(new LambdaQueryWrapper<SysParam>().eq(SysParam::getParamKey, key));
        if (old == null) {
            throw new BusinessException("参数不存在");
        }
        String value = body.get("value") == null ? null : String.valueOf(body.get("value")).trim();
        if (value == null || value.isEmpty()) {
            throw new BusinessException("参数值不能为空");
        }
        if ("NUMBER".equals(old.getValueType())) {
            try {
                int v = Integer.parseInt(value);
                if (v <= 0) {
                    throw new BusinessException("参数值必须为正整数");
                }
                if ("log_retain_days".equals(key) && v < 180) {
                    throw new BusinessException("日志保留天数不得少于 180 天");
                }
            } catch (NumberFormatException e) {
                throw new BusinessException("参数值必须为正整数");
            }
        }
        SysParam upd = new SysParam();
        upd.setId(old.getId());
        upd.setParamValue(value);
        paramMapper.updateById(upd);
        paramService.refresh();
        operationLogService.log("BASE", "查询参数", "修改参数 " + key + "：" + old.getParamValue() + " → " + value);
        return Result.ok();
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
