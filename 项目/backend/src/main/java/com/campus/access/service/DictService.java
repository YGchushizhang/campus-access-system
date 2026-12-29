package com.campus.access.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.access.entity.SysDictItem;
import com.campus.access.mapper.SysDictItemMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class DictService {

    private final SysDictItemMapper itemMapper;
    private final Map<String, List<SysDictItem>> cache = new ConcurrentHashMap<>();

    @PostConstruct
    public void refresh() {
        cache.clear();
        List<SysDictItem> all = itemMapper.selectList(new LambdaQueryWrapper<SysDictItem>()
                .orderByAsc(SysDictItem::getDictCode).orderByAsc(SysDictItem::getSort).orderByAsc(SysDictItem::getId));
        for (SysDictItem item : all) {
            cache.computeIfAbsent(item.getDictCode(), k -> new ArrayList<>()).add(item);
        }
    }

    /** 包含停用项，用于历史记录名称展示 */
    public List<SysDictItem> allItems(String dictCode) {
        return cache.getOrDefault(dictCode, new ArrayList<>());
    }

    /** 仅启用项，用于下拉选项 */
    public List<SysDictItem> enabledItems(String dictCode) {
        List<SysDictItem> list = new ArrayList<>();
        for (SysDictItem item : allItems(dictCode)) {
            if (item.getStatus() != null && item.getStatus() == 1) {
                list.add(item);
            }
        }
        return list;
    }

    public String name(String dictCode, String itemCode) {
        if (itemCode == null) {
            return null;
        }
        for (SysDictItem item : allItems(dictCode)) {
            if (itemCode.equalsIgnoreCase(item.getItemCode())) {
                return item.getItemName();
            }
        }
        return itemCode;
    }

    /** 将编码或中文名称解析为字典编码；无法识别时返回 null */
    public String resolve(String dictCode, String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        String v = raw.trim();
        for (SysDictItem item : allItems(dictCode)) {
            if (v.equalsIgnoreCase(item.getItemCode()) || v.equals(item.getItemName())) {
                return item.getItemCode();
            }
        }
        return null;
    }

    public Map<String, String> codeToName(String dictCode) {
        Map<String, String> map = new LinkedHashMap<>();
        for (SysDictItem item : allItems(dictCode)) {
            map.put(item.getItemCode(), item.getItemName());
        }
        return map;
    }
}
