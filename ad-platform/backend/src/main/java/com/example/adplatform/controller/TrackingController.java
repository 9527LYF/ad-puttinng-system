package com.example.adplatform.controller;

import com.example.adplatform.service.BillingService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/events")
public class TrackingController {
    private final BillingService billingService;

    public TrackingController(BillingService billingService) {
        this.billingService = billingService;
    }

    @PostMapping("/impression")
    public ResponseEntity<?> impression(@RequestHeader(value = "X-Api-Key", required = false) String apiKey,
                                        @RequestBody Map<String, Object> body) {
        String result = billingService.recordImpression(
            parseAdId(body),
            str(body.get("uid")),
            str(body.get("slotId")),
            str(body.get("requestId")),
            apiKey,
            str(body.get("serveId"))
        );
        return ResponseEntity.ok(Map.of("result", result));
    }

    @PostMapping("/click")
    public ResponseEntity<?> click(@RequestHeader(value = "X-Api-Key", required = false) String apiKey,
                                   @RequestBody Map<String, Object> body) {
        String result = billingService.recordClick(
            parseAdId(body),
            str(body.get("uid")),
            str(body.get("slotId")),
            str(body.get("requestId")),
            apiKey,
            str(body.get("serveId"))
        );
        return ResponseEntity.ok(Map.of("result", result));
    }

    private Long parseAdId(Map<String, Object> body) {
        Object raw = body.get("adId");
        if (raw == null) return null;
        try {
            return Long.valueOf(String.valueOf(raw).trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String str(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}
