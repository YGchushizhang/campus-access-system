package com.campus.access.common;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

public class TimeUtil {
    public static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    public static final DateTimeFormatter DT_MIN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    public static final DateTimeFormatter D = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public static LocalDateTime parseDateTime(String s) {
        if (s == null || s.trim().isEmpty()) {
            return null;
        }
        String v = s.trim();
        try {
            if (v.length() == 10) {
                return LocalDate.parse(v, D).atStartOfDay();
            }
            if (v.contains("T")) {
                return LocalDateTime.parse(v);
            }
            if (v.length() == 16) {
                return LocalDateTime.parse(v, DT_MIN);
            }
            return LocalDateTime.parse(v, DT);
        } catch (DateTimeParseException e) {
            throw new BusinessException("时间格式错误，应为 yyyy-MM-dd HH:mm:ss");
        }
    }

    public static LocalDateTime parseDateTimeEnd(String s) {
        LocalDateTime t = parseDateTime(s);
        if (t == null) {
            return null;
        }
        if (s.trim().length() == 10) {
            return t.plusDays(1).minusSeconds(1);
        }
        return t;
    }

    public static LocalDate parseDate(String s) {
        if (s == null || s.trim().isEmpty()) {
            return null;
        }
        try {
            String v = s.trim();
            if (v.length() > 10) {
                return parseDateTime(v).toLocalDate();
            }
            return LocalDate.parse(v, D);
        } catch (DateTimeParseException e) {
            throw new BusinessException("日期格式错误，应为 yyyy-MM-dd");
        }
    }

    public static String format(LocalDateTime t) {
        return t == null ? "" : t.format(DT);
    }
}
