package com.campus.access.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.campus.access.entity.Person;
import com.campus.access.mapper.PersonMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PersonService {

    private final PersonMapper personMapper;

    public Person matchByKey(String key) {
        return matchByKey(key, null);
    }

    /**
     * 按卡号 / 学号 / 工号 / 证件号匹配人员（上报接口与导入共用），仅匹配启用且通行时间在有效期内的人员
     */
    public Person matchByKey(String key, LocalDateTime passTime) {
        if (key == null || key.trim().isEmpty()) {
            return null;
        }
        String k = key.trim();
        LocalDate passDate = passTime == null ? LocalDate.now() : passTime.toLocalDate();
        List<Person> list = personMapper.selectList(new LambdaQueryWrapper<Person>()
                .and(w -> w.eq(Person::getCardNo, k).or().eq(Person::getStudentNo, k)
                        .or().eq(Person::getStaffNo, k).or().eq(Person::getIdCard, k))
                .eq(Person::getStatus, 1)
                .and(w -> w.isNull(Person::getValidFrom).or().le(Person::getValidFrom, passDate))
                .and(w -> w.isNull(Person::getValidTo).or().ge(Person::getValidTo, passDate))
                .orderByAsc(Person::getId)
                .last("LIMIT 1"));
        return list.isEmpty() ? null : list.get(0);
    }

    /**
     * 校验学号/工号/门禁卡号唯一（有效人员范围内），返回冲突描述；无冲突返回 null
     */
    public String findConflict(Person p, Long excludeId) {
        if (p.getCardNo() != null && !p.getCardNo().isBlank()) {
            if (exists(Person::getCardNo, p.getCardNo().trim(), excludeId)) {
                return "门禁卡号已存在：" + p.getCardNo().trim();
            }
        }
        if (p.getStudentNo() != null && !p.getStudentNo().isBlank()) {
            if (exists(Person::getStudentNo, p.getStudentNo().trim(), excludeId)) {
                return "学号已存在：" + p.getStudentNo().trim();
            }
        }
        if (p.getStaffNo() != null && !p.getStaffNo().isBlank()) {
            if (exists(Person::getStaffNo, p.getStaffNo().trim(), excludeId)) {
                return "工号已存在：" + p.getStaffNo().trim();
            }
        }
        return null;
    }

    private boolean exists(com.baomidou.mybatisplus.core.toolkit.support.SFunction<Person, String> col,
                           String value, Long excludeId) {
        LambdaQueryWrapper<Person> w = new LambdaQueryWrapper<Person>()
                .eq(col, value).eq(Person::getStatus, 1);
        if (excludeId != null) {
            w.ne(Person::getId, excludeId);
        }
        return personMapper.selectCount(w) > 0;
    }
}
