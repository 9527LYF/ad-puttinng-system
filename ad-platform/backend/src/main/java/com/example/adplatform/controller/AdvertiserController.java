package com.example.adplatform.controller;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/advertiser")
@CrossOrigin(origins = "*")
public class AdvertiserController {
    private final AdRepository adRepository;
    private final AuthService authService;

    public AdvertiserController(AdRepository adRepository, AuthService authService) {
        this.adRepository = adRepository;
        this.authService = authService;
    }

    @PostMapping("/ads")
    public ResponseEntity<?> createAd(@RequestHeader(value = "X-Token", required = false) String token,
                                      @RequestBody Map<String, Object> body) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER", "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要投放商权限"));

        Ad ad = new Ad();
        ad.setMemberId(user.getMemberId());
        ad.setTitle(String.valueOf(body.getOrDefault("title", "")));
        ad.setCreativeUrl(String.valueOf(body.getOrDefault("creativeUrl", "")));
        ad.setBudget(Double.valueOf(String.valueOf(body.getOrDefault("budget", "0"))));
        ad.setBillingType(String.valueOf(body.getOrDefault("billingType", "CPC")));
        ad.setBidPrice(Double.valueOf(String.valueOf(body.getOrDefault("bidPrice", "1"))));
        ad.setTargetTags(String.valueOf(body.getOrDefault("targetTags", "")));
        ad.setStatus("PENDING");
        return ResponseEntity.ok(adRepository.save(ad));
    }

    @GetMapping("/ads")
    public ResponseEntity<?> myAds(@RequestHeader(value = "X-Token", required = false) String token) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER", "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要投放商权限"));
        List<Ad> ads = adRepository.findAll();
        if (user.getMemberId() != null) {
            ads = ads.stream().filter(a -> user.getMemberId().equals(a.getMemberId())).toList();
        }
        return ResponseEntity.ok(ads);
    }
}
