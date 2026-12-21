package com.example.feedmedia.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * 调用平台身份中心校验消费者登录 token，得到可信的 uid / username。
 * 媒体站只做内容与互动，账号归属仍由平台身份中心负责。
 */
@Component
public class PlatformIdentity {
    private static final Logger log = LoggerFactory.getLogger(PlatformIdentity.class);
    private final CrossSiteClient crossSiteClient;

    @Value("${platform.url}")
    private String platformUrl;

    public PlatformIdentity(CrossSiteClient crossSiteClient) {
        this.crossSiteClient = crossSiteClient;
    }

    /** 返回 {uid, username}；token 为空、无效或平台不可达时返回 null。 */
    @SuppressWarnings("unchecked")
    public Map<String, String> verify(String token) {
        if (token == null || token.isBlank()) return null;
        try {
            String encoded = URLEncoder.encode(token.trim(), StandardCharsets.UTF_8);
            ResponseEntity<Map> resp = crossSiteClient.get(platformUrl + "/api/identity/me?token=" + encoded, Map.class);
            Map<String, Object> body = resp.getBody();
            if (body == null || !Boolean.TRUE.equals(body.get("ok")) || body.get("uid") == null) return null;
            Object name = body.get("username");
            return Map.of(
                "uid", String.valueOf(body.get("uid")),
                "username", name == null ? "" : String.valueOf(name)
            );
        } catch (Exception e) {
            log.debug("校验平台身份失败: {}", e.getMessage());
            return null;
        }
    }
}
