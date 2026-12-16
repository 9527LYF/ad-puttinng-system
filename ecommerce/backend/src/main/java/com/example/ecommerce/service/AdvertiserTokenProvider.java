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

@Component
public class AdvertiserTokenProvider {
    private static final Logger log = LoggerFactory.getLogger(AdvertiserTokenProvider.class);

    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${platform.url}")
    private String platformUrl;

    private String cachedToken;

    public synchronized String token() {
        if (cachedToken != null) return cachedToken;
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            Map<String, String> body = Map.of("username", "advertiser", "password", "123456");
            ResponseEntity<Map> resp = restTemplate.postForEntity(
                platformUrl + "/api/auth/login", new HttpEntity<>(body, headers), Map.class);
            if (resp.getBody() != null && resp.getBody().get("token") != null) {
                cachedToken = String.valueOf(resp.getBody().get("token"));
                log.info("获取投放商令牌成功: {}", cachedToken.substring(0, 8));
            }
        } catch (Exception e) {
            log.warn("获取投放商令牌失败: {}", e.getMessage());
        }
        return cachedToken;
    }
}
