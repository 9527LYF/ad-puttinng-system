package com.example.newsmedia.controller;

import com.example.newsmedia.config.CrossSiteClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/events")
@CrossOrigin(origins = "*")
public class EventProxyController {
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
            payload.put("requestId", "news-" + UUID.randomUUID());
        }
        try {
            ResponseEntity<Map> resp = crossSiteClient.post(platformUrl + path, payload, Map.class);
            return ResponseEntity.ok(resp.getBody());
        } catch (Exception e) {
            return ResponseEntity.ok(Map.of("result", "FORWARD_FAILED"));
        }
    }
}
