package com.example.feedmedia.controller;

import com.example.feedmedia.config.CrossSiteClient;
import com.example.feedmedia.config.PlatformIdentity;
import com.example.feedmedia.entity.AdSlot;
import com.example.feedmedia.repository.AdSlotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/ads")
public class AdProxyController {
    private static final Logger log = LoggerFactory.getLogger(AdProxyController.class);
    private final CrossSiteClient crossSiteClient;
    private final AdSlotRepository slotRepository;
    private final PlatformIdentity platformIdentity;

    @Value("${platform.url}")
    private String platformUrl;

    public AdProxyController(CrossSiteClient crossSiteClient, AdSlotRepository slotRepository,
                             PlatformIdentity platformIdentity) {
        this.crossSiteClient = crossSiteClient;
        this.slotRepository = slotRepository;
        this.platformIdentity = platformIdentity;
    }

    @GetMapping("/serve")
    public ResponseEntity<?> serve(@RequestParam(defaultValue = "") String token,
                                   @RequestHeader(value = "X-Token", required = false) String headerToken,
                                   @RequestParam(defaultValue = "") String slotId,
                                   @RequestParam(defaultValue = "") String excludeAdIds,
                                   @RequestParam(defaultValue = "") String contextTags) {
        // 只接受已登录消费者：uid 由平台 token 验签得出，不接受前端直传 uid，防止匿名套用他人身份取广告/消耗频控
        String userToken = headerToken != null && !headerToken.isBlank() ? headerToken : token;
        Map<String, String> who = platformIdentity.verify(userToken);
        if (who == null || who.get("uid") == null || who.get("uid").isBlank()) {
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }
        String uid = who.get("uid");
        // 第三轮：使用前端传来的真实广告位；旧调用不传 slotId 时回退到本媒体的第一个广告位
        String effectiveSlotId = slotId;
        if (effectiveSlotId == null || effectiveSlotId.isBlank()) {
            effectiveSlotId = slotRepository.findAll().stream()
                .sorted(java.util.Comparator.comparing(AdSlot::getId))
                .map(AdSlot::getPlatformSlotId)
                .filter(s -> s != null && !s.isBlank())
                .findFirst().orElse("");
        }
        String url = platformUrl + "/api/ads/serve?uid="
            + java.net.URLEncoder.encode(uid, java.nio.charset.StandardCharsets.UTF_8)
            + "&slotId=" + java.net.URLEncoder.encode(effectiveSlotId, java.nio.charset.StandardCharsets.UTF_8);
        if (excludeAdIds != null && !excludeAdIds.isBlank()) {
            // 仅允许数字/逗号并原样拼进 query：预先 URLEncoder 会把逗号编成 %2C，
            // RestTemplate 再编码一次导致签名（按规范化 query 计算）与平台实际收到的不一致 401
            String safeExclude = excludeAdIds.replaceAll("[^0-9,]", "");
            if (!safeExclude.isBlank()) url += "&excludeAdIds=" + safeExclude;
        }
        if (contextTags != null && !contextTags.isBlank()) {
            // UTF-8 编码一次；CrossSiteClient.getExact 按精确 URI 发送，避免 RestTemplate 再次编码 % 导致验签 401
            url += "&contextTags=" + java.net.URLEncoder.encode(contextTags, java.nio.charset.StandardCharsets.UTF_8);
        }
        try {
            Map<String, String> headers = Map.of("X-Token", userToken);
            ResponseEntity<Map> resp = crossSiteClient.getExactWithHeaders(url, headers, Map.class);
            return ResponseEntity.ok(resp.getBody());
        } catch (Exception e) {
            // 平台不可达：不静默吞，记录日志并回传降级标记，前端可提示；不破坏成功响应结构
            log.warn("广告分发代理调用平台失败(uid={}): {}", uid, e.getMessage());
            Map<String, Object> degraded = new LinkedHashMap<>();
            degraded.put("ad", java.util.Collections.emptyMap());
            degraded.put("degraded", true);
            return ResponseEntity.ok(degraded);
        }
    }
}
