package com.example.adplatform.controller;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.entity.Settlement;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.ClickRepository;
import com.example.adplatform.repository.ImpressionRepository;
import com.example.adplatform.repository.SettlementRepository;
import com.example.adplatform.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/report")
@CrossOrigin(origins = "*")
public class ReportController {
    private final AdRepository adRepository;
    private final ImpressionRepository impressionRepository;
    private final ClickRepository clickRepository;
    private final SettlementRepository settlementRepository;
    private final AuthService authService;

    public ReportController(AdRepository adRepository, ImpressionRepository impressionRepository,
                            ClickRepository clickRepository, SettlementRepository settlementRepository,
                            AuthService authService) {
        this.adRepository = adRepository;
        this.impressionRepository = impressionRepository;
        this.clickRepository = clickRepository;
        this.settlementRepository = settlementRepository;
        this.authService = authService;
    }

    @GetMapping("/ads")
    public ResponseEntity<?> adReport(@RequestHeader(value = "X-Token", required = false) String token) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER", "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要投放商权限"));

        List<Map<String, Object>> rows = new ArrayList<>();
        List<Ad> ads = adRepository.findAll();
        if (user.getMemberId() != null) {
            ads = ads.stream().filter(a -> user.getMemberId().equals(a.getMemberId())).toList();
        }
        for (Ad ad : ads) {
            long imp = impressionRepository.countByAdId(ad.getId());
            long clk = clickRepository.countByAdId(ad.getId());
            double ctr = imp == 0 ? 0 : (clk * 100.0 / imp);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("adId", ad.getId());
            row.put("title", ad.getTitle());
            row.put("billingType", ad.getBillingType());
            row.put("impressions", imp);
            row.put("clicks", clk);
            row.put("ctr", Math.round(ctr * 100) / 100.0);
            row.put("budget", ad.getBudget());
            rows.add(row);
        }
        return ResponseEntity.ok(rows);
    }

    @GetMapping("/settlements")
    public ResponseEntity<?> settlements(@RequestHeader(value = "X-Token", required = false) String token,
                                         @RequestParam(required = false) String q,
                                         @RequestParam(required = false) Integer page,
                                         @RequestParam(required = false) Integer size) {
        PlatformUser user = authService.requireRole(token, "SLOT_PROVIDER", "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要广告位提供者权限"));
        List<Settlement> all = settlementRepository.findAll();
        // 媒体主只看自己的结算单；管理员看全部
        if (!"ADMIN".equals(user.getRole()) && user.getMemberId() != null) {
            final Long mid = user.getMemberId();
            all = all.stream().filter(s -> mid.equals(s.getMediaMemberId())).toList();
        }
        if (q != null && !q.isBlank()) {
            String needle = q.trim().toLowerCase();
            all = all.stream().filter(s ->
                (s.getMediaName() != null && s.getMediaName().toLowerCase().contains(needle)) ||
                (s.getBillingType() != null && s.getBillingType().toLowerCase().contains(needle))
            ).toList();
        }
        // 不传 page 时返回全量 List，兼容旧前端（只增不减）
        if (page == null) return ResponseEntity.ok(all);
        int p = Math.max(0, page);
        int s = (size == null || size < 1) ? 10 : Math.min(size, 100);
        int from = Math.min(p * s, all.size());
        int to = Math.min(from + s, all.size());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", all.subList(from, to));
        result.put("total", all.size());
        result.put("page", p);
        result.put("size", s);
        return ResponseEntity.ok(result);
    }

    /** 新增：报表汇总卡片（只增接口） */
    @GetMapping("/summary")
    public ResponseEntity<?> summary(@RequestHeader(value = "X-Token", required = false) String token) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER", "SLOT_PROVIDER", "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要投放商或媒体主权限"));

        List<Ad> ads = adRepository.findAll();
        List<Settlement> settlements = settlementRepository.findAll();
        boolean advertiser = "ADVERTISER".equals(user.getRole());
        boolean provider = "SLOT_PROVIDER".equals(user.getRole());
        final Long providerId = provider ? user.getMemberId() : null;
        if (advertiser && user.getMemberId() != null) {
            final Long mid = user.getMemberId();
            ads = ads.stream().filter(a -> mid.equals(a.getMemberId())).toList();
            Set<Long> adIds = ads.stream().map(Ad::getId).collect(java.util.stream.Collectors.toSet());
            settlements = settlements.stream().filter(s -> adIds.contains(s.getAdId())).toList();
        } else if (provider && user.getMemberId() != null) {
            final Long mid = user.getMemberId();
            settlements = settlements.stream().filter(s -> mid.equals(s.getMediaMemberId())).toList();
            Set<Long> adIds = settlements.stream().map(Settlement::getAdId).collect(java.util.stream.Collectors.toSet());
            ads = ads.stream().filter(a -> adIds.contains(a.getId())).toList();
        }

        long imp = 0, clk = 0;
        if (providerId != null) {
            // 媒体主只看本媒体归属的事件（第三轮新增 mediaMemberId），而不是该广告在全网的曝光/点击
            imp = impressionRepository.findAll().stream()
                .filter(e -> providerId.equals(e.getMediaMemberId())).count();
            clk = clickRepository.findAll().stream()
                .filter(e -> providerId.equals(e.getMediaMemberId())).count();
        } else {
            for (Ad ad : ads) {
                imp += impressionRepository.countByAdId(ad.getId());
                clk += clickRepository.countByAdId(ad.getId());
            }
        }
        double spend = settlements.stream().mapToDouble(s -> s.getAmount() == null ? 0 : s.getAmount()).sum();
        long activeAds = ads.stream().filter(a -> "APPROVED".equals(a.getStatus())).count();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("impressions", imp);
        out.put("clicks", clk);
        out.put("ctr", imp == 0 ? 0 : Math.round((clk * 100.0 / imp) * 100) / 100.0);
        out.put("spend", Math.round(spend * 100) / 100.0);
        out.put("activeAds", activeAds);
        out.put("settlements", settlements.size());
        return ResponseEntity.ok(out);
    }

    /** 新增：按日时间序列（近 days 天，只增接口） */
    @GetMapping("/timeseries")
    public ResponseEntity<?> timeseries(@RequestHeader(value = "X-Token", required = false) String token,
                                        @RequestParam(required = false, defaultValue = "7") Integer days) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER", "SLOT_PROVIDER", "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要投放商或媒体主权限"));
        int d = (days == null || days < 1) ? 7 : Math.min(days, 90);
        LocalDate start = LocalDate.now().minusDays(d - 1L);

        List<Ad> ads = adRepository.findAll();
        if ("ADVERTISER".equals(user.getRole()) && user.getMemberId() != null) {
            final Long mid = user.getMemberId();
            ads = ads.stream().filter(a -> mid.equals(a.getMemberId())).toList();
        }
        Set<Long> adIds = ads.stream().map(Ad::getId).collect(java.util.stream.Collectors.toSet());
        final Long providerId = "SLOT_PROVIDER".equals(user.getRole()) ? user.getMemberId() : null;

        Map<LocalDate, long[]> byDay = new TreeMap<>();
        for (int i = 0; i < d; i++) byDay.put(start.plusDays(i), new long[]{0, 0});
        impressionRepository.findAll().stream()
            .filter(e -> e.getCreatedAt() != null && !e.getCreatedAt().toLocalDate().isBefore(start)
                && (providerId != null ? providerId.equals(e.getMediaMemberId()) : adIds.contains(e.getAdId())))
            .forEach(e -> byDay.computeIfAbsent(e.getCreatedAt().toLocalDate(), k -> new long[]{0, 0})[0]++);
        clickRepository.findAll().stream()
            .filter(e -> e.getCreatedAt() != null && !e.getCreatedAt().toLocalDate().isBefore(start)
                && (providerId != null ? providerId.equals(e.getMediaMemberId()) : adIds.contains(e.getAdId())))
            .forEach(e -> byDay.computeIfAbsent(e.getCreatedAt().toLocalDate(), k -> new long[]{0, 0})[1]++);

        List<Map<String, Object>> rows = new ArrayList<>();
        for (Map.Entry<LocalDate, long[]> e : byDay.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", e.getKey().toString());
            row.put("impressions", e.getValue()[0]);
            row.put("clicks", e.getValue()[1]);
            rows.add(row);
        }
        return ResponseEntity.ok(rows);
    }
}
