package com.example.ecommerce.service;

import com.example.ecommerce.config.CrossSiteClient;
import com.example.ecommerce.entity.Ad;
import com.example.ecommerce.repository.AdRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

@Service
public class AdService {
    private static final Logger log = LoggerFactory.getLogger(AdService.class);

    private final AdRepository adRepository;
    private final CrossSiteClient crossSiteClient;
    private final AdvertiserTokenProvider tokenProvider;
    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${platform.url}")
    private String platformUrl;

    public AdService(AdRepository adRepository, CrossSiteClient crossSiteClient, AdvertiserTokenProvider tokenProvider) {
        this.adRepository = adRepository;
        this.crossSiteClient = crossSiteClient;
        this.tokenProvider = tokenProvider;
    }

    @Transactional
    public Ad create(Map<String, Object> body) {
        Ad ad = new Ad();
        ad.setTitle(String.valueOf(body.getOrDefault("title", "")));
        ad.setCreativeUrl(String.valueOf(body.getOrDefault("creativeUrl", "")));
        ad.setBudget(Double.valueOf(String.valueOf(body.getOrDefault("budget", "0"))));
        ad.setBillingType(String.valueOf(body.getOrDefault("billingType", "CPC")));
        ad.setBidPrice(Double.valueOf(String.valueOf(body.getOrDefault("bidPrice", "1"))));
        ad.setTargetTags(String.valueOf(body.getOrDefault("targetTags", "")));
        ad.setStatus("PENDING");
        ad = adRepository.save(ad);

        String token = tokenProvider.token();
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            if (token != null) headers.set("X-Token", token);
            Map<String, Object> payload = Map.of(
                "title", ad.getTitle(),
                "creativeUrl", ad.getCreativeUrl(),
                "budget", ad.getBudget(),
                "billingType", ad.getBillingType(),
                "bidPrice", ad.getBidPrice(),
                "targetTags", ad.getTargetTags()
            );
            ResponseEntity<Map> resp = restTemplate.postForEntity(
                platformUrl + "/api/advertiser/ads", new HttpEntity<>(payload, headers), Map.class);
            if (resp.getBody() != null && resp.getBody().get("id") != null) {
                ad.setPlatformAdId(Long.valueOf(String.valueOf(resp.getBody().get("id"))));
                adRepository.save(ad);
            }
        } catch (Exception e) {
            log.warn("提交广告到平台失败: {}", e.getMessage());
        }
        return ad;
    }

    public List<Ad> list() {
        return adRepository.findAll();
    }

    /** 按状态筛选广告列表（status 为空/ALL 时返回全部） */
    public List<Ad> list(String status) {
        List<Ad> all = adRepository.findAll();
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) return all;
        String needle = status.trim().toUpperCase();
        return all.stream().filter(a -> needle.equals(a.getStatus())).toList();
    }

    public List<Map<String, Object>> report() {
        String token = tokenProvider.token();
        try {
            HttpHeaders headers = new HttpHeaders();
            if (token != null) headers.set("X-Token", token);
            ResponseEntity<List> resp = restTemplate.exchange(
                platformUrl + "/api/report/ads", org.springframework.http.HttpMethod.GET,
                new HttpEntity<>(headers), List.class);
            if (resp.getBody() == null) return List.of();
            List<Map<String, Object>> result = new java.util.ArrayList<>();
            for (Object item : resp.getBody()) {
                if (item instanceof Map) result.add((Map<String, Object>) item);
            }
            return result;
        } catch (Exception e) {
            log.warn("查询报表失败: {}", e.getMessage());
            return List.of();
        }
    }

    /** 4B 验收反馈：平台真实用户兴趣标签选项（只读代理）。 */
    public List<Map<String, Object>> tagOptions() {
        String token = tokenProvider.token();
        try {
            HttpHeaders headers = new HttpHeaders();
            if (token != null) headers.set("X-Token", token);
            ResponseEntity<List> resp = restTemplate.exchange(
                platformUrl + "/api/advertiser/tags", org.springframework.http.HttpMethod.GET,
                new HttpEntity<>(headers), List.class);
            if (resp.getBody() == null) return List.of();
            List<Map<String, Object>> result = new java.util.ArrayList<>();
            for (Object item : resp.getBody()) {
                if (item instanceof Map) result.add((Map<String, Object>) item);
            }
            return result;
        } catch (Exception e) {
            log.warn("查询兴趣标签选项失败: {}", e.getMessage());
            return List.of();
        }
    }

    @Transactional
    public int syncFromPlatform() {
        String token = tokenProvider.token();
        try {
            HttpHeaders headers = new HttpHeaders();
            if (token != null) headers.set("X-Token", token);
            ResponseEntity<List> resp = restTemplate.exchange(
                platformUrl + "/api/advertiser/ads", org.springframework.http.HttpMethod.GET,
                new HttpEntity<>(headers), List.class);
            if (resp.getBody() == null) return 0;
            int updated = 0;
            for (Object item : resp.getBody()) {
                if (!(item instanceof Map)) continue;
                Map<?, ?> m = (Map<?, ?>) item;
                Object id = m.get("id");
                if (id == null) continue;
                Ad local = adRepository.findByPlatformAdId(Long.valueOf(String.valueOf(id))).orElse(null);
                if (local == null) continue;
                Object statusVal = m.get("status");
                local.setStatus(statusVal == null ? local.getStatus() : String.valueOf(statusVal));
                Object reason = m.get("rejectReason");
                local.setRejectReason(reason == null ? null : String.valueOf(reason));
                adRepository.save(local);
                updated++;
            }
            return updated;
        } catch (Exception e) {
            log.warn("同步广告状态失败: {}", e.getMessage());
            return 0;
        }
    }
}
