package com.pipewise.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.pipewise.common.ApiException;
import com.pipewise.common.Json;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HexFormat;

/** 无状态会话令牌：base64(payload).hmac，7 天有效 */
@Component
public class TokenService {

    @Value("${pipewise.auth.secret:change-me-in-production}")
    private String secret;

    @Value("${pipewise.auth.ttl-hours:168}")
    private long ttlHours;

    public record Principal(String username, String roles) {
        public boolean has(String role) {
            return roles != null && (roles.contains("ADMIN") || roles.contains(role));
        }
    }

    public String issue(String username, String roles) {
        long exp = System.currentTimeMillis() + ttlHours * 3600_000L;
        String payload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(Json.obj().put("u", username).put("r", roles).put("e", exp)
                        .toString().getBytes(StandardCharsets.UTF_8));
        return payload + "." + sign(payload);
    }

    public Principal verify(String token) {
        if (token == null || !token.contains(".")) {
            throw new ApiException(401, "UNAUTHENTICATED", "缺少或无效的登录凭证");
        }
        String[] parts = token.split("\\.");
        if (parts.length != 2 || !constantTimeEquals(sign(parts[0]), parts[1])) {
            throw new ApiException(401, "UNAUTHENTICATED", "登录凭证无效");
        }
        JsonNode payload = Json.parseOrNull(new String(Base64.getUrlDecoder().decode(parts[0]), StandardCharsets.UTF_8));
        if (payload == null || payload.path("e").asLong() < System.currentTimeMillis()) {
            throw new ApiException(401, "TOKEN_EXPIRED", "登录已过期，请重新登录");
        }
        return new Principal(payload.path("u").asText(), payload.path("r").asText());
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a.length() != b.length()) return false;
        int result = 0;
        for (int i = 0; i < a.length(); i++) result |= a.charAt(i) ^ b.charAt(i);
        return result == 0;
    }
}
