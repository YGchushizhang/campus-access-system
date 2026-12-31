package com.campus.access.common;

public class MaskUtil {
    /**
     * 是否形如身份证号（15 位或 18 位），用于未匹配记录按 person_key 回退展示时判敏。
     */
    public static boolean looksIdCard(String v) {
        if (v == null) {
            return false;
        }
        String s = v.trim();
        return s.matches("\\d{15}") || s.matches("\\d{17}[\\dXx]");
    }

    /**
     * 脱敏规则（NFR-06）：显示前 3 后 4 位，其余为 *，长度不足时整体打码。
     */
    public static String mask(String v) {
        if (v == null || v.isEmpty()) {
            return v;
        }
        int len = v.length();
        if (len <= 4) {
            return "*".repeat(len);
        }
        if (len <= 7) {
            return v.charAt(0) + "*".repeat(len - 2) + v.charAt(len - 1);
        }
        return v.substring(0, 3) + "*".repeat(len - 7) + v.substring(len - 4);
    }
}
