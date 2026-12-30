package com.campus.access.service;

import com.campus.access.entity.AnomalyRecord;
import com.campus.access.entity.AnomalyRule;
import com.campus.access.entity.PassRecord;
import com.campus.access.mapper.AccessPointMapper;
import com.campus.access.mapper.AnomalyRecordMapper;
import com.campus.access.mapper.AnomalyRuleMapper;
import com.campus.access.mapper.PassRecordMapper;
import com.campus.access.mapper.WatchListMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 异常规则引擎单元测试（03 FR-17～FR-20 / AC-11 / 06 §3 单元测试覆盖重点）
 */
@ExtendWith(MockitoExtension.class)
class AnomalyEngineTest {

    @Mock
    private AnomalyRuleMapper ruleMapper;
    @Mock
    private AnomalyRecordMapper anomalyMapper;
    @Mock
    private PassRecordMapper passRecordMapper;
    @Mock
    private WatchListMapper watchListMapper;
    @Mock
    private AccessPointMapper pointMapper;

    @InjectMocks
    private AnomalyEngine engine;

    private LocalDateTime passTime;

    @BeforeEach
    void setUp() {
        passTime = LocalDateTime.of(2026, 12, 30, 23, 30, 0);
    }

    private AnomalyRule rule(long id, String type) {
        AnomalyRule r = new AnomalyRule();
        r.setId(id);
        r.setRuleCode("R-" + type);
        r.setRuleType(type);
        r.setEnabled(1);
        r.setPriority(1);
        return r;
    }

    private PassRecord record() {
        PassRecord r = new PassRecord();
        r.setId(1001L);
        r.setEventId("EVT-UNIT-0001");
        r.setPersonId(42L);
        r.setPointId(1L);
        r.setDirection("IN");
        r.setPassTime(passTime);
        r.setPassResult("SUCCESS");
        return r;
    }

    @Test
    @DisplayName("无权限通行命中 NO_PERMISSION 并生成 HIGH 级别异常")
    void noPermissionHit() {
        PassRecord r = record();
        r.setPassResult("FAIL");
        r.setFailReason("NO_PERMISSION");
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule(1L, "NO_PERMISSION")));
        when(anomalyMapper.selectCount(any())).thenReturn(0L);

        engine.evaluate(r);

        ArgumentCaptor<AnomalyRecord> captor = ArgumentCaptor.forClass(AnomalyRecord.class);
        verify(anomalyMapper).insert(captor.capture());
        assertEquals("HIGH", captor.getValue().getLevel());
        assertEquals("PENDING", captor.getValue().getStatus());
        assertNotNull(captor.getValue().getAnomalyNo());
    }

    @Test
    @DisplayName("非工作时段跨零点（23:30 处于 22:00~06:00）命中 OFF_HOURS")
    void offHoursCrossMidnight() {
        AnomalyRule rule = rule(2L, "OFF_HOURS");
        rule.setStartTime("22:00");
        rule.setEndTime("06:00");
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));
        when(anomalyMapper.selectCount(any())).thenReturn(0L);

        engine.evaluate(record());

        ArgumentCaptor<AnomalyRecord> captor = ArgumentCaptor.forClass(AnomalyRecord.class);
        verify(anomalyMapper).insert(captor.capture());
        assertEquals("OFF_HOURS", captor.getValue().getRuleType());
        assertEquals("MEDIUM", captor.getValue().getLevel());
    }

    @Test
    @DisplayName("非工作时段范围外（12:30）不命中 OFF_HOURS")
    void offHoursOutsideWindow() {
        AnomalyRule rule = rule(2L, "OFF_HOURS");
        rule.setStartTime("22:00");
        rule.setEndTime("06:00");
        PassRecord r = record();
        r.setPassTime(LocalDateTime.of(2026, 12, 30, 12, 30, 0));
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));

        engine.evaluate(r);

        verify(anomalyMapper, never()).insert(any(AnomalyRecord.class));
    }

    @Test
    @DisplayName("短时多次失败窗口计数达到阈值命中 MULTI_FAIL")
    void multiFailWindow() {
        AnomalyRule rule = rule(3L, "MULTI_FAIL");
        rule.setThresholdCount(3);
        rule.setThresholdMinutes(5);
        PassRecord r = record();
        r.setPassResult("FAIL");
        r.setFailReason("VERIFY_FAILED");
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));
        when(passRecordMapper.countFailInWindow(any(), any(), any())).thenReturn(3);
        when(anomalyMapper.selectCount(any())).thenReturn(0L);

        engine.evaluate(r);

        ArgumentCaptor<AnomalyRecord> captor = ArgumentCaptor.forClass(AnomalyRecord.class);
        verify(anomalyMapper).insert(captor.capture());
        assertEquals("MULTI_FAIL", captor.getValue().getRuleType());
        assertEquals("HIGH", captor.getValue().getLevel());
    }

    @Test
    @DisplayName("连续同向通行命中 REVERSE_PASS，反向通行不命中")
    void reversePass() {
        AnomalyRule rule = rule(4L, "REVERSE_PASS");
        rule.setThresholdMinutes(30);
        PassRecord r = record();
        PassRecord prev = record();
        prev.setId(1000L);
        prev.setPassTime(passTime.minusMinutes(10));
        prev.setDirection("IN");
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));
        when(passRecordMapper.selectLastByPersonPoint(any(), any(), any(), any())).thenReturn(prev);
        when(anomalyMapper.selectCount(any())).thenReturn(0L);

        engine.evaluate(r);
        verify(anomalyMapper).insert(any(AnomalyRecord.class));

        r.setDirection("OUT");
        engine.evaluate(r);
        verify(anomalyMapper, org.mockito.Mockito.times(1)).insert(any(AnomalyRecord.class));
    }

    @Test
    @DisplayName("同一事件同一规则已存在异常时不再重复生成")
    void deduplicateAnomaly() {
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule(6L, "STRANGER")));
        when(anomalyMapper.selectCount(any())).thenReturn(1L);
        PassRecord r = record();
        r.setPersonId(null);

        engine.evaluate(r);

        verify(anomalyMapper, never()).insert(any(AnomalyRecord.class));
    }

    @Test
    @DisplayName("点位适用范围不匹配时不生成异常")
    void pointScopeNotApplicable() {
        AnomalyRule rule = rule(1L, "NO_PERMISSION");
        rule.setPointIds("2,3");
        PassRecord r = record();
        r.setPassResult("FAIL");
        r.setFailReason("NO_PERMISSION");
        when(ruleMapper.selectList(any())).thenReturn(List.of(rule));

        engine.evaluate(r);

        verify(anomalyMapper, never()).insert(any(AnomalyRecord.class));
    }
}
