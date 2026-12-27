package com.example.newsmedia.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.util.Map;

@Component
public class CrossSiteClient {
    private final RestTemplate restTemplate;

    public CrossSiteClient(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    @Value("${site.api.key}")
    private String apiKey;

    @Value("${site.api.secret}")
    private String secret;

    public <T> ResponseEntity<T> post(String url, Object body, Class<T> responseType) {
        String json = toJson(body);
        long ts = System.currentTimeMillis();
        String nonce = java.util.UUID.randomUUID().toString().replace("-", "");
        java.net.URI uri = java.net.URI.create(url);
        String path = uri.getPath();
        String query = uri.getRawQuery();
        String sig = ApiSigner.sign(secret, "POST", path, query, ts, nonce, json);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Api-Key", apiKey);
        headers.set("X-Timestamp", String.valueOf(ts));
        headers.set("X-Nonce", nonce);
        headers.set("X-Signature", sig);
        return restTemplate.exchange(url, HttpMethod.POST, new HttpEntity<>(json, headers), responseType);
    }

    public <T> ResponseEntity<T> get(String url, Class<T> responseType) {
        long ts = System.currentTimeMillis();
        String nonce = java.util.UUID.randomUUID().toString().replace("-", "");
        java.net.URI uri = java.net.URI.create(url);
        String path = uri.getPath();
        String query = uri.getRawQuery();
        String sig = ApiSigner.sign(secret, "GET", path, query, ts, nonce, "");
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Api-Key", apiKey);
        headers.set("X-Timestamp", String.valueOf(ts));
        headers.set("X-Nonce", nonce);
        headers.set("X-Signature", sig);
        return restTemplate.exchange(url, HttpMethod.GET, new HttpEntity<>(headers), responseType);
    }

    /**
     * 按已编码的精确 URI 发送并签同一 raw query，避免含中文/百分号转义的 query 被 RestTemplate 二次编码。
     * 仅供广告代理等需要透传 UTF-8 query 的调用使用；普通 GET 保持原 get 不变。
     */
    public <T> ResponseEntity<T> getExact(String encodedUrl, Class<T> responseType) {
        long ts = System.currentTimeMillis();
        String nonce = java.util.UUID.randomUUID().toString().replace("-", "");
        java.net.URI uri = java.net.URI.create(encodedUrl);
        String path = uri.getPath();
        String query = uri.getRawQuery();
        String sig = ApiSigner.sign(secret, "GET", path, query, ts, nonce, "");
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Api-Key", apiKey);
        headers.set("X-Timestamp", String.valueOf(ts));
        headers.set("X-Nonce", nonce);
        headers.set("X-Signature", sig);
        return restTemplate.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), responseType);
    }

    public <T> ResponseEntity<T> getWithHeaders(String url, java.util.Map<String, String> extraHeaders,
                                                Class<T> responseType) {
        long ts = System.currentTimeMillis();
        String nonce = java.util.UUID.randomUUID().toString().replace("-", "");
        java.net.URI uri = java.net.URI.create(url);
        String sig = ApiSigner.sign(secret, "GET", uri.getPath(), uri.getRawQuery(), ts, nonce, "");
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Api-Key", apiKey);
        headers.set("X-Timestamp", String.valueOf(ts));
        headers.set("X-Nonce", nonce);
        headers.set("X-Signature", sig);
        if (extraHeaders != null) extraHeaders.forEach(headers::set);
        return restTemplate.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), responseType);
    }

    public <T> ResponseEntity<T> getExactWithHeaders(String encodedUrl, java.util.Map<String, String> extraHeaders,
                                                     Class<T> responseType) {
        long ts = System.currentTimeMillis();
        String nonce = java.util.UUID.randomUUID().toString().replace("-", "");
        java.net.URI uri = java.net.URI.create(encodedUrl);
        String sig = ApiSigner.sign(secret, "GET", uri.getPath(), uri.getRawQuery(), ts, nonce, "");
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-Api-Key", apiKey);
        headers.set("X-Timestamp", String.valueOf(ts));
        headers.set("X-Nonce", nonce);
        headers.set("X-Signature", sig);
        if (extraHeaders != null) extraHeaders.forEach(headers::set);
        return restTemplate.exchange(uri, HttpMethod.GET, new HttpEntity<>(headers), responseType);
    }

    private String toJson(Object body) {
        if (body == null) return "";
        try {
            return new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(body);
        } catch (Exception e) {
            throw new IllegalStateException("failed to serialize request body", e);
        }
    }
}
