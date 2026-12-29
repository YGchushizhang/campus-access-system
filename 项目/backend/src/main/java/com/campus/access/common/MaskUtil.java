package com.campus.access.common;

public class MaskUtil {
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
