package com.campus.access.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 脱敏工具单元测试（03 NFR-06 / 06 §3 单元测试覆盖重点）
 */
class MaskUtilTest {

    @Test
    @DisplayName("18 位模拟身份证号显示前 3 后 4 位，中间 11 位打码")
    void maskIdCard() {
        String masked = MaskUtil.mask("320102200512345678");
        assertEquals("320***********5678", masked);
        assertEquals(18, masked.length());
    }

    @Test
    @DisplayName("11 位模拟手机号显示前 3 后 4 位，中间 4 位打码")
    void maskPhone() {
        assertEquals("138****5678", MaskUtil.mask("13812345678"));
    }

    @Test
    @DisplayName("长度小于或等于 4 的短串整体打码")
    void maskShortString() {
        assertEquals("****", MaskUtil.mask("1234"));
        assertEquals("***", MaskUtil.mask("abc"));
    }

    @Test
    @DisplayName("5~7 位串保留首尾各 1 位，中间打码")
    void maskMediumString() {
        assertEquals("1***5", MaskUtil.mask("12345"));
        assertEquals("1*****7", MaskUtil.mask("1234567"));
    }

    @Test
    @DisplayName("空值与 null 原样返回")
    void maskNullOrEmpty() {
        assertNull(MaskUtil.mask(null));
        assertEquals("", MaskUtil.mask(""));
    }
}
