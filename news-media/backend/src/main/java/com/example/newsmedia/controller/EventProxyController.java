package com.example.newsmedia.controller;

import com.example.newsmedia.config.CrossSiteClient;
import com.example.newsmedia.config.EventRateLimiter;
import com.example.newsmedia.config.PlatformIdentity;
import com.example.newsmedia.entity.AdSlot;
import com.example.newsmedia.repository.AdSlotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/** 事件代理：必须登录用户 + 稳定 requestId/serveId + 本站广告位，不再自动生成随机 requestId。 */
@RestController
@RequestMapping("/api/events")
public class EventProxyController {
    private static final Logger log = LoggerFactory.getLogger(EventProxyController.class);
    private final CrossSiteClient crossSiteClient;
    private final AdSlotRepository slotRepository;
    private final PlatformIdentity platformIdentity;
    private final EventRateLimiter rateLimiter;

    @Value("${platform.url}")
    private String platformUrl;

    public EventProxyController(CrossSiteClient crossSiteClient, AdSlotRepository slotRepository,
                                PlatformIdentity platformIdentity, EventRateLimiter rateLimiter) {
        this.crossSiteClient = crossSiteClient;
        this.slotRepository = slotRepository;
        this.platformIdentity = platformIdentity;
        this.rateLimiter = rateLimiter;
    }

    @PostMapping("/impression")
    public ResponseEntity<?> impression(@RequestHeader(value = "X-Token", required = false) String headerToken,
                                        @RequestBody Map<String, Object> body) {
        return forward("/api/events/impression", "impression", body, headerToken);
    }

    @PostMapping("/click")
    public ResponseEntity<?> click(@RequestHeader(value = "X-Token", required = false) String headerToken,
                                   @RequestBody Map<String, Object> body) {
        return forward("/api/events/click", "click", body, headerToken);
    }

    private ResponseEntity<?> forward(String path, String type, Map<String, Object> body, String headerToken) {
        Map<String, Object> payload = body == null ? new HashMap<>() : new HashMap<>(body);
        String token = headerToken != null && !headerToken.isBlank()
            ? headerToken : (payload.get("token") == null ? null : String.valueOf(payload.get("token")));
        Map<String, String> who = platformIdentity.verify(token);
        if (who == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        String requestId = payload.get("requestId") == null ? "" : String.valueOf(payload.get("requestId")).trim();
        if (requestId.isEmpty() || requestId.length() > 128) {
            return ResponseEntity.badRequest().body(Map.of("error", "requestId 必填（1-128）"));
        }
        String serveId = payload.get("serveId") == null ? "" : String.valueOf(payload.get("serveId")).trim();
        if (serveId.isEmpty() || serveId.length() > 64) {
            return ResponseEntity.badRequest().body(Map.of("error", "serveId 必填（1-64）"));
        }
        String slotId = payload.get("slotId") == null ? "" : String.valueOf(payload.get("slotId")).trim();
        AdSlot slot = slotRepository.findByPlatformSlotId(slotId).orElse(null);
        if (slot == null) return ResponseEntity.status(403).body(Map.of("error", "广告位不存在或不属于本站"));
        if (Boolean.FALSE.equals(slot.getEnabled())) {
            return ResponseEntity.status(403).body(Map.of("error", "广告位已停用"));
        }
        String uid = who.get("uid");
        String adKey = String.valueOf(payload.get("adId") == null ? "" : payload.get("adId")).trim();
        long adIdValue;
        try {
            adIdValue = Long.parseLong(adKey);
        } catch (NumberFormatException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "adId 无效"));
        }
        if (adIdValue <= 0) return ResponseEntity.badRequest().body(Map.of("error", "adId 无效"));
        adKey = String.valueOf(adIdValue);
        payload.put("adId", adIdValue);
        if (!rateLimiter.allow(type + ":" + uid + ":" + adKey + ":" + slotId)) {
            return ResponseEntity.status(429).body(Map.of("error", "上报过于频繁，请稍后再试"));
        }
        payload.remove("token");
        payload.put("uid", uid);
        payload.put("requestId", requestId);
        payload.put("serveId", serveId);
        try {
            ResponseEntity<Map> resp = crossSiteClient.post(platformUrl + path, payload, Map.class);
            return ResponseEntity.ok(resp.getBody());
        } catch (Exception e) {
            log.warn("事件代理转发失败(path={}, requestId={}): {}", path, requestId, e.getMessage());
            return ResponseEntity.ok(Map.of("result", "FORWARD_FAILED"));
        }
    }
}
