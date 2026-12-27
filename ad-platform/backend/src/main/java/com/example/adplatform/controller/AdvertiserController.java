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
        String title = text(body.get("title"));
        if (title == null || title.length() > 60) {
            return ResponseEntity.badRequest().body(Map.of("error", "广告标题必填且不超过 60 字"));
        }
        String creativeUrl = text(body.get("creativeUrl"));
        if (creativeUrl == null || creativeUrl.length() > 2048 || !safeCreativeUrl(creativeUrl)) {
            return ResponseEntity.badRequest().body(Map.of("error", "素材 URL 无效（支持 /uploads/、/products/、http(s) 或 data:image）"));
        }
        String billingType = text(body.get("billingType"));
        billingType = billingType == null ? "CPC" : billingType.toUpperCase();
        if (!"CPC".equals(billingType) && !"CPM".equals(billingType)) {
            return ResponseEntity.badRequest().body(Map.of("error", "计费方式仅支持 CPC / CPM"));
        }
        Double budget = parseDouble(body.get("budget"));
        if (budget == null || !Double.isFinite(budget) || budget < 1 || budget > 1_000_000) {
            return ResponseEntity.badRequest().body(Map.of("error", "预算需在 1–1,000,000 之间"));
        }
        Double bidPrice = parseDouble(body.get("bidPrice"));
        if (bidPrice == null || !Double.isFinite(bidPrice) || bidPrice < 0.1 || bidPrice > 10_000) {
            return ResponseEntity.badRequest().body(Map.of("error", "出价需在 0.1–10,000 之间"));
        }
        String targetTags = text(body.get("targetTags"));
        if (targetTags == null || targetTags.length() > 200) {
            return ResponseEntity.badRequest().body(Map.of("error", "定向标签必填且不超过 200 字"));
        }
        String[] parts = targetTags.split(",");
        if (parts.length == 0) return ResponseEntity.badRequest().body(Map.of("error", "定向标签必填"));
        StringBuilder normalizedTags = new StringBuilder();
        for (String part : parts) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            if (t.length() > 20 || t.indexOf('?') >= 0) {
                return ResponseEntity.badRequest().body(Map.of("error", "单个定向标签需为 1–20 字"));
            }
            if (normalizedTags.length() > 0) normalizedTags.append(',');
            normalizedTags.append(t);
        }
        if (normalizedTags.length() == 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "定向标签必填"));
        }
        Ad ad = new Ad();
        ad.setMemberId(user.getMemberId());
        ad.setExternalId(externalId);
        ad.setTitle(title);
        ad.setCreativeUrl(creativeUrl);
        ad.setBudget(budget);
        ad.setBillingType(billingType);
        ad.setBidPrice(bidPrice);
        ad.setTargetTags(normalizedTags.toString());
        ad.setStatus("PENDING");
        return ResponseEntity.ok(adRepository.save(ad));
    }

    @GetMapping("/ads")
    public ResponseEntity<?> myAds(@RequestHeader(value = "X-Token", required = false) String token) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER", "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要投放商权限"));
        boolean admin = "ADMIN".equals(user.getRole());
        if (!admin && user.getMemberId() == null) return ResponseEntity.ok(List.of());
        List<Ad> ads = adRepository.findAll();
        if (!admin) {
            ads = ads.stream().filter(a -> user.getMemberId().equals(a.getMemberId())).toList();
        }
        return ResponseEntity.ok(ads);
    }

    /** 4B：广告主暂停自己的 APPROVED 广告；PAUSED 不再进入 serve 候选。 */
    @PostMapping("/ads/{id}/pause")
    public ResponseEntity<?> pause(@RequestHeader(value = "X-Token", required = false) String token,
                                   @PathVariable Long id) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER", "ADMIN");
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
        PlatformUser user = authService.requireRole(token, "ADVERTISER", "ADMIN");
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
        PlatformUser user = authService.requireRole(token, "ADVERTISER", "ADMIN");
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

    /** 管理员可操作全部广告（包括管理员在建投放里创建的 memberId 为空的广告）；投放商仅能操作自己名下广告。 */
    private boolean owns(PlatformUser user, Ad ad) {
        if ("ADMIN".equals(user.getRole())) return true;
        return user.getMemberId() != null && user.getMemberId().equals(ad.getMemberId());
    }

    private static String text(Object value) {
        if (value == null) return null;
        String s = String.valueOf(value).trim();
        return s.isEmpty() ? null : s;
    }

    private static Double parseDouble(Object value) {
        if (value == null) return null;
        try {
            return Double.parseDouble(String.valueOf(value).trim());
        } catch (Exception e) {
            return null;
        }
    }

    private static final java.util.List<String> SAFE_DATA_IMAGE_PREFIXES = java.util.List.of(
        "data:image/png;base64,", "data:image/jpeg;base64,", "data:image/jpg;base64,",
        "data:image/gif;base64,", "data:image/webp;base64,");

    private static boolean safeCreativeUrl(String url) {
        return url.startsWith("/uploads/") || url.startsWith("/products/")
            || url.startsWith("http://") || url.startsWith("https://")
            || isSafeDataImage(url);
    }

    private static boolean isSafeDataImage(String url) {
        String lower = url.toLowerCase(java.util.Locale.ROOT);
        for (String prefix : SAFE_DATA_IMAGE_PREFIXES) {
            if (lower.startsWith(prefix)) return true;
        }
        return false;
    }
}
