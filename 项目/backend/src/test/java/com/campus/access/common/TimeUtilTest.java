package com.campus.access.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 时间范围与格式解析单元测试（03 FR-12 / 06 §3 单元测试覆盖重点）
 */
class TimeUtilTest {

    @Test
    @DisplayName("支持 yyyy-MM-dd、yyyy-MM-dd HH:mm 与 yyyy-MM-dd HH:mm:ss")
    void parseDateTimeFormats() {
        assertEquals(LocalDateTime.of(2026, 12, 30, 0, 0, 0), TimeUtil.parseDateTime("2026-12-30"));
        assertEquals(LocalDateTime.of(2026, 12, 30, 9, 5, 0), TimeUtil.parseDateTime("2026-12-30 09:05"));
        assertEquals(LocalDateTime.of(2026, 12, 30, 9, 5, 8), TimeUtil.parseDateTime("2026-12-30 09:05:08"));
    }

    @Test
    @DisplayName("非法格式与空值处理")
    void parseDateTimeInvalidOrBlank() {
        assertNull(TimeUtil.parseDateTime(null));
        assertNull(TimeUtil.parseDateTime("   "));
        assertThrows(BusinessException.class, () -> TimeUtil.parseDateTime("2026/12/30 09:00:00"));
        assertThrows(BusinessException.class, () -> TimeUtil.parseDateTime("2026-13-45 09:00:00"));
    }

    @Test
    @DisplayName("仅日期的结束时间扩展至当日 23:59:59")
    void parseDateTimeEnd() {
        assertEquals(LocalDateTime.of(2026, 12, 30, 23, 59, 59), TimeUtil.parseDateTimeEnd("2026-12-30"));
        assertEquals(LocalDateTime.of(2026, 12, 30, 9, 0, 0), TimeUtil.parseDateTimeEnd("2026-12-30 09:00:00"));
    }

    @Test
    @DisplayName("parseDate 与 format 正常往返")
    void parseDateAndFormat() {
        assertEquals(LocalDate.of(2026, 12, 30), TimeUtil.parseDate("2026-12-30 09:05:08"));
        assertEquals("2026-12-30 09:05:08", TimeUtil.format(LocalDateTime.of(2026, 12, 30, 9, 5, 8)));
        assertEquals("", TimeUtil.format(null));
        assertThrows(BusinessException.class, () -> TimeUtil.parseDate("not-a-date"));
    }
}
