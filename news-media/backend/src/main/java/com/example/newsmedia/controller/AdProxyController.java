package com.example.newsmedia.controller;

import com.example.newsmedia.config.CrossSiteClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/ads")
@CrossOrigin(origins = "*")
public class AdProxyController {
    private final CrossSiteClient crossSiteClient;

    @Value("${platform.url}")
    private String platformUrl;

    public AdProxyController(CrossSiteClient crossSiteClient) {
        this.crossSiteClient = crossSiteClient;
    }

    @GetMapping("/serve")
    public ResponseEntity<?> serve(@RequestParam(defaultValue = "U001") String uid,
                                   @RequestParam(defaultValue = "") String token) {
        String url = platformUrl + "/api/ads/serve?uid=" + uid + "&slotId=news-banner-1";
        if (token != null && !token.isBlank()) {
            url += "&token=" + java.net.URLEncoder.encode(token, java.nio.charset.StandardCharsets.UTF_8);
        }
        try {
            ResponseEntity<Map> resp = crossSiteClient.get(url, Map.class);
            return ResponseEntity.ok(resp.getBody());
        } catch (Exception e) {
            return ResponseEntity.ok(Map.of("ad", java.util.Collections.emptyMap()));
        }
    }
}
