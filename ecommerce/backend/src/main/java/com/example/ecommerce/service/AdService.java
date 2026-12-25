package com.example.ecommerce.service;

import com.example.ecommerce.config.CrossSiteClient;
import com.example.ecommerce.entity.Ad;
import com.example.ecommerce.repository.AdRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AdService {
    private static final Logger log = LoggerFactory.getLogger(AdService.class);

    private final AdRepository adRepository;
    private final CrossSiteClient crossSiteClient;
    private final AdvertiserTokenProvider tokenProvider;
    private final RestTemplate restTemplate;

    @Value("${platform.url}")
    private String platformUrl;

    public AdService(AdRepository adRepository, CrossSiteClient crossSiteClient,
                     AdvertiserTokenProvider tokenProvider, RestTemplate restTemplate) {
        this.adRepository = adRepository;
        this.crossSiteClient = crossSiteClient;
        this.tokenProvider = tokenProvider;
        this.restTemplate = restTemplate;
    }

    /** 兼容旧调用。 */
    public Ad create(Map<String, Object> body) {
        return create(body, null);
    }

    /**
     * 本地广告先落库并提交；平台调用放在数据库事务外，失败留待定时任务按 externalId 幂等重试。
     */
    public Ad create(Map<String, Object> body, String merchantToken) {
        String title = text(body.get("title"));
        if (title == null || title.length() > 60) throw new IllegalArgumentException("广告标题必填且不超过 60 字");
        String creativeUrl = text(body.get("creativeUrl"));
        if (creativeUrl == null || creativeUrl.length() > 2048 || !(creativeUrl.startsWith("/uploads/")
            || creativeUrl.startsWith("/products/") || creativeUrl.startsWith("http://")
            || creativeUrl.startsWith("https://") || creativeUrl.startsWith("data:image/"))) {
            throw new IllegalArgumentException("素材 URL 无效");
        }
        String billingType = text(body.get("billingType"));
        billingType = billingType == null ? "CPC" : billingType.toUpperCase();
        if (!"CPC".equals(billingType) && !"CPM".equals(billingType)) {
            throw new IllegalArgumentException("计费方式仅支持 CPC / CPM");
        }
        Double budget = parseDouble(body.get("budget"));
        if (budget == null || !Double.isFinite(budget) || budget < 1 || budget > 1_000_000) {
            throw new IllegalArgumentException("预算需在 1–1,000,000 之间");
        }
        Double bidPrice = parseDouble(body.get("bidPrice"));
        if (bidPrice == null || !Double.isFinite(bidPrice) || bidPrice < 0.1 || bidPrice > 10_000) {
            throw new IllegalArgumentException("出价需在 0.1–10,000 之间");
        }
        String targetTags = text(body.get("targetTags"));
        if (targetTags == null || targetTags.length() > 200) {
            throw new IllegalArgumentException("定向标签必填且不超过 200 字");
        }
        Ad ad = new Ad();
        ad.setTitle(title);
        ad.setCreativeUrl(creativeUrl);
        ad.setBudget(budget);
        ad.setBillingType(billingType);
        ad.setBidPrice(bidPrice);
        ad.setTargetTags(targetTags);
        ad.setStatus("PENDING");
        ad = adRepository.save(ad);
        submitToPlatform(ad, merchantToken);
        return adRepository.findById(ad.getId()).orElse(ad);
    }

    private static String text(Object value) {
        if (value == null) return null;
        String s = String.valueOf(value).trim();
        return s.isEmpty() ? null : s;
    }

    private static Double parseDouble(Object value) {
        if (value == null) return null;
        try {
            return Double.parseDouble(String.valueOf(value).trim());
        } catch (Exception e) {
            return null;
        }
    }

    /** 定时/手动重试尚未成功登记到平台的本地广告。 */
    public int retryPendingAds() {
        int ok = 0;
        for (Ad ad : adRepository.findByPlatformAdIdIsNullOrderByIdAsc()) {
            if (submitToPlatform(ad, null)) ok++;
        }
        return ok;
    }

    private boolean submitToPlatform(Ad local, String preferredToken) {
        try {
            String token = preferredToken != null && !preferredToken.isBlank() ? preferredToken : tokenProvider.token();
            if (token != null && !token.isBlank()) {
                try {
                    callCreate(local, token);
                    return true;
                } catch (HttpStatusCodeException e) {
                    if (e.getStatusCode().value() != 401 && e.getStatusCode().value() != 403) throw e;
                    if (preferredToken != null && !preferredToken.isBlank()) {
                        tokenProvider.invalidate();
                        String fallback = tokenProvider.token();
                        if (fallback == null || fallback.isBlank()) throw e;
                        callCreate(local, fallback);
                        return true;
                    }
                    tokenProvider.invalidate();
                    String retry = tokenProvider.token();
                    if (retry == null || retry.isBlank()) throw e;
                    callCreate(local, retry);
                    return true;
                }
            }
        } catch (Exception e) {
            log.warn("提交广告到平台失败(localId={}): {}", local.getId(), e.getMessage());
        } finally {
            local.setSyncAttempts((local.getSyncAttempts() == null ? 0 : local.getSyncAttempts()) + 1);
            local.setLastSyncAttemptAt(LocalDateTime.now());
            adRepository.save(local);
        }
        return false;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private void callCreate(Ad local, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Token", token);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", local.getTitle());
        payload.put("creativeUrl", local.getCreativeUrl());
        payload.put("budget", local.getBudget());
        payload.put("billingType", local.getBillingType());
        payload.put("bidPrice", local.getBidPrice());
        payload.put("targetTags", local.getTargetTags());
        payload.put("externalId", "shop-ad-" + local.getId());
        ResponseEntity<Map> resp = restTemplate.postForEntity(
            platformUrl + "/api/advertiser/ads", new HttpEntity<>(payload, headers), Map.class);
        if (resp.getBody() != null && resp.getBody().get("id") != null) {
            local.setPlatformAdId(Long.valueOf(String.valueOf(resp.getBody().get("id"))));
            adRepository.save(local);
        } else {
            throw new IllegalStateException("平台未返回广告 ID");
        }
    }

    public List<Ad> list() {
        return adRepository.findAll();
    }

    public List<Ad> list(String status) {
        List<Ad> all = adRepository.findAll();
        if (status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)) return all;
        String needle = status.trim().toUpperCase();
        return all.stream().filter(a -> needle.equals(a.getStatus())).toList();
    }

    public List<Map<String, Object>> report() {
        ResponseEntity<List> resp = exchangeWithServiceToken(
            platformUrl + "/api/report/ads", HttpMethod.GET, null, List.class);
        if (resp == null || resp.getBody() == null) return List.of();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : resp.getBody()) {
            if (item instanceof Map) result.add((Map<String, Object>) item);
        }
        return result;
    }

    public List<Map<String, Object>> tagOptions() {
        ResponseEntity<List> resp = exchangeWithServiceToken(
            platformUrl + "/api/advertiser/tags", HttpMethod.GET, null, List.class);
        if (resp == null || resp.getBody() == null) return List.of();
        List<Map<String, Object>> result = new ArrayList<>();
        for (Object item : resp.getBody()) {
            if (item instanceof Map) result.add((Map<String, Object>) item);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    private ResponseEntity<List> exchangeWithServiceToken(String url, HttpMethod method, Object body, Class<List> type) {
        try {
            return doExchange(url, method, body, tokenProvider.token());
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode().value() == 401 || e.getStatusCode().value() == 403) {
                tokenProvider.invalidate();
                try {
                    return doExchange(url, method, body, tokenProvider.token());
                } catch (Exception retry) {
                    log.warn("平台调用重试失败: {}", retry.getMessage());
                    return null;
                }
            }
            log.warn("平台调用失败: {}", e.getMessage());
            return null;
        } catch (Exception e) {
            log.warn("平台调用失败: {}", e.getMessage());
            return null;
        }
    }

    private ResponseEntity<List> doExchange(String url, HttpMethod method, Object body, String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) headers.set("X-Token", token);
        if (body != null) headers.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.exchange(url, method, new HttpEntity<>(body, headers), List.class);
    }

    /** 定时同步平台审核状态/拒绝原因/预算，不在 GET 请求路径中执行。 */
    @SuppressWarnings("unchecked")
    public int syncFromPlatform() {
        try {
            ResponseEntity<List> resp = exchangeWithServiceToken(
                platformUrl + "/api/advertiser/ads", HttpMethod.GET, null, List.class);
            if (resp == null || resp.getBody() == null) return 0;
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
                Object budget = m.get("budget");
                if (budget instanceof Number n) local.setBudget(n.doubleValue());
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
