package com.campus.access.security;

import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class CaptchaService {

    private static final String CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final long EXPIRE_MS = 5 * 60 * 1000L;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, CacheItem> cache = new ConcurrentHashMap<>();

    private record CacheItem(String code, long expireAt) {
    }

    public Map<String, String> generate() {
        if (cache.size() > 2000) {
            long now = System.currentTimeMillis();
            cache.entrySet().removeIf(e -> e.getValue().expireAt < now);
        }
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 4; i++) {
            code.append(CHARS.charAt(random.nextInt(CHARS.length())));
        }
        String id = UUID.randomUUID().toString().replace("-", "");
        cache.put(id, new CacheItem(code.toString(), System.currentTimeMillis() + EXPIRE_MS));
        String svg = buildSvg(code.toString());
        String image = "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(svg.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return Map.of("captchaId", id, "image", image);
    }

    public boolean validate(String captchaId, String input) {
        if (captchaId == null || input == null) {
            return false;
        }
        CacheItem item = cache.remove(captchaId);
        if (item == null || item.expireAt < System.currentTimeMillis()) {
            return false;
        }
        return item.code.equalsIgnoreCase(input.trim());
    }

    private String buildSvg(String code) {
        String[] colors = {"#1f4e79", "#8a3b12", "#2d6a4f", "#6a1b9a", "#b71c1c"};
        StringBuilder sb = new StringBuilder();
        sb.append("<svg xmlns='http://www.w3.org/2000/svg' width='112' height='40' viewBox='0 0 112 40'>");
        sb.append("<rect width='112' height='40' rx='6' fill='#f2f5f9'/>");
        for (int i = 0; i < 5; i++) {
            int x1 = random.nextInt(112), y1 = random.nextInt(40), x2 = random.nextInt(112), y2 = random.nextInt(40);
            sb.append("<line x1='").append(x1).append("' y1='").append(y1).append("' x2='").append(x2)
                    .append("' y2='").append(y2).append("' stroke='#c5d0dc' stroke-width='1'/>");
        }
        for (int i = 0; i < 4; i++) {
            int angle = random.nextInt(30) - 15;
            int y = 28 + random.nextInt(5) - 2;
            sb.append("<text x='").append(12 + i * 24).append("' y='").append(y).append("' fill='")
                    .append(colors[random.nextInt(colors.length)]).append("' font-size='24' font-weight='bold' ")
                    .append("font-family='Arial' transform='rotate(").append(angle).append(" ")
                    .append(18 + i * 24).append(" 20)'>").append(code.charAt(i)).append("</text>");
        }
        sb.append("</svg>");
        return sb.toString();
    }
}
