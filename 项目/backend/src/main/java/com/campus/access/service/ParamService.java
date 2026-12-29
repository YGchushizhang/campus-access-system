package com.campus.access.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.access.entity.SysParam;
import com.campus.access.mapper.SysParamMapper;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class ParamService {

    private final SysParamMapper paramMapper;
    private final Map<String, String> cache = new ConcurrentHashMap<>();

    @PostConstruct
    public void refresh() {
        cache.clear();
        for (SysParam p : paramMapper.selectList(new LambdaQueryWrapper<>())) {
            cache.put(p.getParamKey(), p.getParamValue());
        }
    }

    public int getInt(String key, int def) {
        try {
            String v = cache.get(key);
            return v == null ? def : Integer.parseInt(v.trim());
        } catch (Exception e) {
            return def;
        }
    }

    public String getString(String key, String def) {
        return cache.getOrDefault(key, def);
    }

    public Map<String, String> all() {
        return cache;
    }
}
