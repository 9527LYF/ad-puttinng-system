package com.example.feedmedia.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/** 媒体主（平台 SLOT_PROVIDER 账号）鉴权：必须是本站所属媒体会员的提供者。 */
@Component
public class ProviderAuth {
    private static final Logger log = LoggerFactory.getLogger(ProviderAuth.class);
    private final RestTemplate restTemplate;

    public ProviderAuth(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Value("${platform.url}")
    private String platformUrl;

    @Value("${site.owner-member-id}")
    private Long ownerMemberId;

    public enum Status { OK, UNAUTHORIZED, FORBIDDEN }

    public record Result(Status status, String username, String error) {}

    public Result authorize(String token) {
        if (token == null || token.isBlank()) return new Result(Status.UNAUTHORIZED, null, "请先登录媒体主账号");
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.set("X-Token", token.trim());
            ResponseEntity<Map> resp = restTemplate.exchange(platformUrl + "/api/auth/me",
                HttpMethod.GET, new HttpEntity<>(headers), Map.class);
            Map<?, ?> body = resp.getBody();
            if (body == null) return new Result(Status.UNAUTHORIZED, null, "登录已失效，请重新登录");
            if (!"SLOT_PROVIDER".equals(String.valueOf(body.get("role")))
                || !String.valueOf(ownerMemberId).equals(String.valueOf(body.get("memberId")))) {
                return new Result(Status.FORBIDDEN, null, "该账号不是本媒体的广告位提供者");
            }
            Object name = body.get("username");
            return new Result(Status.OK, name == null ? "" : String.valueOf(name), null);
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode().value() == 401) {
                return new Result(Status.UNAUTHORIZED, null, "登录已失效，请重新登录");
            }
            log.warn("媒体主身份校验失败: {}", e.getMessage());
            return new Result(Status.UNAUTHORIZED, null, "身份校验失败，请稍后重试");
        } catch (Exception e) {
            log.warn("媒体主身份校验连接平台失败: {}", e.getMessage());
            return new Result(Status.UNAUTHORIZED, null, "无法连接平台身份中心，请稍后重试");
        }
    }
}
