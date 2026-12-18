package com.example.feedmedia.controller;

import com.example.feedmedia.config.CrossSiteClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/events")
@CrossOrigin(origins = "*")
public class EventProxyController {
    private static final Logger log = LoggerFactory.getLogger(EventProxyController.class);
    private final CrossSiteClient crossSiteClient;

    @Value("${platform.url}")
    private String platformUrl;

    public EventProxyController(CrossSiteClient crossSiteClient) {
        this.crossSiteClient = crossSiteClient;
    }

    @PostMapping("/impression")
    public ResponseEntity<?> impression(@RequestBody Map<String, Object> body) {
        return forward("/api/events/impression", body);
    }

    @PostMapping("/click")
    public ResponseEntity<?> click(@RequestBody Map<String, Object> body) {
        return forward("/api/events/click", body);
    }

    private ResponseEntity<?> forward(String path, Map<String, Object> body) {
        Map<String, Object> payload = new java.util.HashMap<>(body);
        if (payload.get("requestId") == null) {
            payload.put("requestId", "feed-" + UUID.randomUUID());
        }
        try {
            ResponseEntity<Map> resp = crossSiteClient.post(platformUrl + path, payload, Map.class);
            return ResponseEntity.ok(resp.getBody());
        } catch (Exception e) {
            // 平台暂不可用：记录日志 + 回传 FORWARD_FAILED（保留既有 result 值契约），前端据此提示
            log.warn("事件代理转发失败(path={}, requestId={}): {}", path, payload.get("requestId"), e.getMessage());
            return ResponseEntity.ok(Map.of("result", "FORWARD_FAILED"));
        }
    }
}
