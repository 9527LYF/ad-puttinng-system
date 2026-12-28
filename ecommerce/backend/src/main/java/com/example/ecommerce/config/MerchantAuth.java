package com.example.ecommerce.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

/** 电商商家鉴权：平台账号需为 ADVERTISER 且 memberId=1（精选商城）。 */
@Component
public class MerchantAuth {
    private final RestTemplate restTemplate;

    public MerchantAuth(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Value("${platform.url}")
    private String platformUrl;

    public enum Status { OK, UNAUTHORIZED, FORBIDDEN }

    public Status authorize(String token) {
        if (token == null || token.isBlank()) return Status.UNAUTHORIZED;
        try {
            Map<?, ?> body = fetchIdentity(token);
            if (body == null) return Status.UNAUTHORIZED;
            if ("ADVERTISER".equals(body.get("role")) && "1".equals(String.valueOf(body.get("memberId")))) {
                return Status.OK;
            }
            return Status.FORBIDDEN;
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode().value() == 401) return Status.UNAUTHORIZED;
            return Status.FORBIDDEN;
        } catch (Exception e) {
            return Status.UNAUTHORIZED;
        }
    }

    /** 平台素材上传同时服务商家后台与平台管理员投放工作台。 */
    public Status authorizeUpload(String token) {
        if (token == null || token.isBlank()) return Status.UNAUTHORIZED;
        try {
            Map<?, ?> body = fetchIdentity(token);
            if (body == null) return Status.UNAUTHORIZED;
            if ("ADMIN".equals(body.get("role"))) return Status.OK;
            if ("ADVERTISER".equals(body.get("role")) && "1".equals(String.valueOf(body.get("memberId")))) {
                return Status.OK;
            }
            return Status.FORBIDDEN;
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode().value() == 401) return Status.UNAUTHORIZED;
            return Status.FORBIDDEN;
        } catch (Exception e) {
            return Status.UNAUTHORIZED;
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private Map<?, ?> fetchIdentity(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Token", token.trim());
        ResponseEntity<Map> resp = restTemplate.exchange(platformUrl + "/api/auth/me",
            HttpMethod.GET, new HttpEntity<>(headers), Map.class);
        return resp.getBody();
    }
}
