package com.campus.access.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证码生成与一次性校验单元测试（03 FR-01 / NFR-04）
 */
class CaptchaServiceTest {

    private static final Pattern TEXT_PATTERN = Pattern.compile(">([A-Z2-9])</text>");

    @Test
    @DisplayName("generate 返回 captchaId 与 base64 SVG 图片，含 4 位验证码")
    void generateReturnsSvgAndId() {
        CaptchaService service = new CaptchaService();
        Map<String, String> result = service.generate();
        assertNotNull(result.get("captchaId"));
        assertTrue(result.get("image").startsWith("data:image/svg+xml;base64,"));
        String svg = new String(Base64.getDecoder().decode(
                result.get("image").substring("data:image/svg+xml;base64,".length())), StandardCharsets.UTF_8);
        Matcher m = TEXT_PATTERN.matcher(svg);
        StringBuilder code = new StringBuilder();
        while (m.find()) {
            code.append(m.group(1));
        }
        assertEquals(4, code.length());
        assertTrue(service.validate(result.get("captchaId"), code.toString().toLowerCase()));
    }

    @Test
    @DisplayName("验证码一次性使用，重复使用或空输入返回 false")
    void validateIsSingleUse() {
        CaptchaService service = new CaptchaService();
        Map<String, String> first = service.generate();
        String svg = new String(Base64.getDecoder().decode(
                first.get("image").substring("data:image/svg+xml;base64,".length())), StandardCharsets.UTF_8);
        Matcher m = TEXT_PATTERN.matcher(svg);
        StringBuilder code = new StringBuilder();
        while (m.find()) {
            code.append(m.group(1));
        }
        assertTrue(service.validate(first.get("captchaId"), code.toString()));
        assertFalse(service.validate(first.get("captchaId"), code.toString()));
        assertFalse(service.validate(null, "ABCD"));
        assertFalse(service.validate("not-exist", "ABCD"));
        assertFalse(service.validate(first.get("captchaId"), null));
    }
}
