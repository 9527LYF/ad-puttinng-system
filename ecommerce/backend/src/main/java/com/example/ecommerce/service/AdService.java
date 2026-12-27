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
        if (creativeUrl == null || creativeUrl.length() > 2048 || !safeCreativeUrl(creativeUrl)) {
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
        // 与平台 /api/advertiser/ads 的校验口径保持一致：单个标签 1–20 字、不能含 ?，避免本地收下后平台 400
        StringBuilder normalizedTags = new StringBuilder();
        for (String part : targetTags.split(",")) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            if (t.length() > 20 || t.indexOf('?') >= 0) {
                throw new IllegalArgumentException("单个定向标签需为 1–20 字");
            }
            if (normalizedTags.length() > 0) normalizedTags.append(',');
            normalizedTags.append(t);
        }
        if (normalizedTags.length() == 0) {
            throw new IllegalArgumentException("定向标签必填");
        }
        Ad ad = new Ad();
        ad.setTitle(title);
        ad.setCreativeUrl(creativeUrl);
        ad.setBudget(budget);
        ad.setBillingType(billingType);
        ad.setBidPrice(bidPrice);
        ad.setTargetTags(normalizedTags.toString());
        ad.setStatus("PENDING");
        ad = adRepository.save(ad);
        submitToPlatform(ad, merchantToken);
        return adRepository.findById(ad.getId()).orElse(ad);
    }

    private static final java.util.List<String> SAFE_DATA_IMAGE_PREFIXES = java.util.List.of(
        "data:image/png;base64,", "data:image/jpeg;base64,", "data:image/jpg;base64,",
        "data:image/gif;base64,", "data:image/webp;base64,");

    private static boolean safeCreativeUrl(String url) {
        return url.startsWith("/uploads/") || url.startsWith("/products/")
            || url.startsWith("http://") || url.startsWith("https://")
            || isSafeDataImage(url);
    }

    private static boolean isSafeDataImage(String url) {
        String lower = url.toLowerCase(java.util.Locale.ROOT);
        for (String prefix : SAFE_DATA_IMAGE_PREFIXES) {
            if (lower.startsWith(prefix)) return true;
        }
        return false;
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

    /** 本地重试上限：超过后标记为提交失败，不再无限重试阻塞定时任务。 */
    @Value("${ads.sync.max-attempts:20}")
    private int maxSyncAttempts;

    /** 定时/手动重试尚未成功登记到平台的本地广告。 */
    public int retryPendingAds() {
        int ok = 0;
        int max = maxSyncAttempts <= 0 ? 20 : maxSyncAttempts;
        for (Ad ad : adRepository.findByPlatformAdIdIsNullOrderByIdAsc()) {
            if ("REJECTED".equals(ad.getStatus())) continue;
            int attempts = ad.getSyncAttempts() == null ? 0 : ad.getSyncAttempts();
            if (attempts >= max) {
                // 网络/平台持续异常：达到上限后停止重试，明确告知用户需要重新创建投放
                ad.setStatus("REJECTED");
                ad.setRejectReason("提交平台失败（已重试 " + attempts + " 次）：" + (ad.getRejectReason() == null ? "平台暂不可用" : ad.getRejectReason()));
                adRepository.save(ad);
                log.warn("广告提交平台超过重试上限，已停止重试(localId={})", ad.getId());
                continue;
            }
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
        } catch (HttpStatusCodeException e) {
            if (e.getStatusCode().value() == 400) {
                // 平台校验不通过属于永久失败：不再重试，直接把原因写回本地广告
                local.setStatus("REJECTED");
                local.setRejectReason(platformRejectReason(e));
                log.warn("平台拒绝创建广告(localId={}): {}", local.getId(), local.getRejectReason());
            } else {
                log.warn("提交广告到平台失败(localId={}): {}", local.getId(), e.getMessage());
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

    private static String platformRejectReason(HttpStatusCodeException e) {
        String msg = null;
        try {
            com.fasterxml.jackson.databind.JsonNode node =
                new com.fasterxml.jackson.databind.ObjectMapper().readTree(e.getResponseBodyAsString());
            if (node != null && node.get("error") != null) msg = node.get("error").asText();
        } catch (Exception ignored) {
            // 非 JSON 响应按通用提示处理
        }
        if (msg == null || msg.isBlank()) msg = "平台返回 400";
        String reason = "平台校验未通过：" + msg;
        return reason.length() > 200 ? reason.substring(0, 200) : reason;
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
