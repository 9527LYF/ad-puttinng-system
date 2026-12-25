package com.example.adplatform.controller;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/advertiser")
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

        String externalId = body.get("externalId") == null || String.valueOf(body.get("externalId")).isBlank()
            ? null : String.valueOf(body.get("externalId")).trim();
        if (externalId != null && externalId.length() > 128) {
            return ResponseEntity.badRequest().body(Map.of("error", "externalId 过长"));
        }
        if (externalId != null && user.getMemberId() != null) {
            Ad existing = adRepository.findByMemberIdAndExternalId(user.getMemberId(), externalId).orElse(null);
            if (existing != null) return ResponseEntity.ok(existing);
        }
        Ad ad = new Ad();
        ad.setMemberId(user.getMemberId());
        ad.setExternalId(externalId);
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

    /** 4B：广告主暂停自己的 APPROVED 广告；PAUSED 不再进入 serve 候选。 */
    @PostMapping("/ads/{id}/pause")
    public ResponseEntity<?> pause(@RequestHeader(value = "X-Token", required = false) String token,
                                   @PathVariable Long id) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要投放商权限"));
        Ad ad = adRepository.findById(id).orElse(null);
        if (ad == null) return ResponseEntity.status(404).body(Map.of("error", "广告不存在"));
        if (!owns(user, ad)) return ResponseEntity.status(403).body(Map.of("error", "无权操作该广告"));
        if (!"APPROVED".equals(ad.getStatus())) {
            return ResponseEntity.status(409).body(Map.of("error", "仅已通过审核的广告可以暂停"));
        }
        ad.setStatus("PAUSED");
        return ResponseEntity.ok(adRepository.save(ad));
    }

    /** 4B：仅 PAUSED → APPROVED 可恢复；其它状态不可绕过审核直接恢复。 */
    @PostMapping("/ads/{id}/resume")
    public ResponseEntity<?> resume(@RequestHeader(value = "X-Token", required = false) String token,
                                    @PathVariable Long id) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要投放商权限"));
        Ad ad = adRepository.findById(id).orElse(null);
        if (ad == null) return ResponseEntity.status(404).body(Map.of("error", "广告不存在"));
        if (!owns(user, ad)) return ResponseEntity.status(403).body(Map.of("error", "无权操作该广告"));
        if (!"PAUSED".equals(ad.getStatus())) {
            return ResponseEntity.status(409).body(Map.of("error", "仅已暂停的广告可以恢复"));
        }
        ad.setStatus("APPROVED");
        return ResponseEntity.ok(adRepository.save(ad));
    }

    /** 4B：APPROVED/PAUSED 广告可加预算；金额 1–1,000,000，最多两位小数。 */
    @PostMapping("/ads/{id}/topup")
    @Transactional
    public ResponseEntity<?> topup(@RequestHeader(value = "X-Token", required = false) String token,
                                   @PathVariable Long id,
                                   @RequestBody(required = false) Map<String, Object> body) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要投放商权限"));
        Ad ad = adRepository.findByIdForUpdate(id).orElse(null);
        if (ad == null) return ResponseEntity.status(404).body(Map.of("error", "广告不存在"));
        if (!owns(user, ad)) return ResponseEntity.status(403).body(Map.of("error", "无权操作该广告"));
        if (!"APPROVED".equals(ad.getStatus()) && !"PAUSED".equals(ad.getStatus())) {
            return ResponseEntity.status(409).body(Map.of("error", "仅已通过审核或已暂停的广告可以追加预算"));
        }
        Object raw = body == null ? null : body.get("amount");
        BigDecimal amount;
        try {
            if (raw == null) throw new NumberFormatException();
            amount = new BigDecimal(String.valueOf(raw).trim());
        } catch (NumberFormatException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "追加金额格式无效（1–1,000,000，最多两位小数）"));
        }
        if (amount.stripTrailingZeros().scale() > 2
            || amount.compareTo(BigDecimal.ONE) < 0
            || amount.compareTo(new BigDecimal("1000000")) > 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "追加金额需在 1–1,000,000 之间，最多两位小数"));
        }
        BigDecimal current = BigDecimal.valueOf(ad.getBudget() == null ? 0 : ad.getBudget());
        ad.setBudget(current.add(amount).setScale(2, RoundingMode.HALF_UP).doubleValue());
        return ResponseEntity.ok(adRepository.save(ad));
    }

    private boolean owns(PlatformUser user, Ad ad) {
        return user.getMemberId() != null && user.getMemberId().equals(ad.getMemberId());
    }
}
