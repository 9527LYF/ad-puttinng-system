package com.example.feedmedia.controller;

import com.example.feedmedia.config.CrossSiteClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/ads")
@CrossOrigin(origins = "*")
public class AdProxyController {
    private static final Logger log = LoggerFactory.getLogger(AdProxyController.class);
    private final CrossSiteClient crossSiteClient;

    @Value("${platform.url}")
    private String platformUrl;

    public AdProxyController(CrossSiteClient crossSiteClient) {
        this.crossSiteClient = crossSiteClient;
    }

    @GetMapping("/serve")
    public ResponseEntity<?> serve(@RequestParam(defaultValue = "U001") String uid,
                                   @RequestParam(defaultValue = "") String token) {
        String url = platformUrl + "/api/ads/serve?uid=" + uid + "&slotId=feed-card-1";
        if (token != null && !token.isBlank()) {
            url += "&token=" + java.net.URLEncoder.encode(token, java.nio.charset.StandardCharsets.UTF_8);
        }
        try {
            ResponseEntity<Map> resp = crossSiteClient.get(url, Map.class);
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
