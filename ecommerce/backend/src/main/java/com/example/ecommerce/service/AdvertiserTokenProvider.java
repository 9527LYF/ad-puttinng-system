package com.example.ecommerce.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/**
 * 电商后台访问平台的专用服务账号 token；凭据来自环境变量，token 有有效期，
 * 平台返回 401/403 时由调用方 invalidate 后重新登录，不再永久缓存。
 */
@Component
public class AdvertiserTokenProvider {
    private static final Logger log = LoggerFactory.getLogger(AdvertiserTokenProvider.class);

    private final RestTemplate restTemplate;

    public AdvertiserTokenProvider(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Value("${platform.url}")
    private String platformUrl;

    @Value("${platform.service.username}")
    private String username;

    @Value("${platform.service.password}")
    private String password;

    @Value("${platform.service.token-ttl-minutes:10}")
    private long tokenTtlMinutes;

    private String cachedToken;
    private long expiresAt;

    public synchronized String token() {
        if (cachedToken != null && System.currentTimeMillis() < expiresAt) return cachedToken;
        return login();
    }

    public synchronized void invalidate() {
        cachedToken = null;
        expiresAt = 0;
    }

    private String login() {
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            Map<String, String> body = Map.of("username", username, "password", password);
            ResponseEntity<Map> resp = restTemplate.postForEntity(
                platformUrl + "/api/auth/login", new HttpEntity<>(body, headers), Map.class);
            if (resp.getBody() != null && resp.getBody().get("token") != null) {
                cachedToken = String.valueOf(resp.getBody().get("token"));
                expiresAt = System.currentTimeMillis() + Math.max(1, tokenTtlMinutes) * 60_000L;
                log.info("获取投放服务令牌成功");
            }
        } catch (Exception e) {
            log.warn("获取投放服务令牌失败: {}", e.getMessage());
            cachedToken = null;
            expiresAt = 0;
        }
        return cachedToken;
    }
}
