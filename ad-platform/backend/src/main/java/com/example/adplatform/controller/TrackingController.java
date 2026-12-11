package com.example.adplatform.controller;

import com.example.adplatform.service.BillingService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/events")
@CrossOrigin(origins = "*")
public class TrackingController {
    private final BillingService billingService;

    public TrackingController(BillingService billingService) {
        this.billingService = billingService;
    }

    @PostMapping("/impression")
    public ResponseEntity<?> impression(@RequestHeader(value = "X-Api-Key", required = false) String apiKey,
                                        @RequestBody Map<String, Object> body) {
        String result = billingService.recordImpression(
            Long.valueOf(String.valueOf(body.get("adId"))),
            String.valueOf(body.getOrDefault("uid", "")),
            String.valueOf(body.getOrDefault("slotId", "")),
            String.valueOf(body.getOrDefault("requestId", "")),
            apiKey
        );
        return ResponseEntity.ok(Map.of("result", result));
    }

    @PostMapping("/click")
    public ResponseEntity<?> click(@RequestHeader(value = "X-Api-Key", required = false) String apiKey,
                                   @RequestBody Map<String, Object> body) {
        String result = billingService.recordClick(
            Long.valueOf(String.valueOf(body.get("adId"))),
            String.valueOf(body.getOrDefault("uid", "")),
            String.valueOf(body.getOrDefault("slotId", "")),
            String.valueOf(body.getOrDefault("requestId", "")),
            apiKey
        );
        return ResponseEntity.ok(Map.of("result", result));
    }
}
