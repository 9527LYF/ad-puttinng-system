package com.example.adplatform.controller;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.entity.Settlement;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.ClickRepository;
import com.example.adplatform.repository.ImpressionRepository;
import com.example.adplatform.repository.SettlementRepository;
import com.example.adplatform.service.AuthService;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.*;

@RestController
@RequestMapping("/api/report")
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

        boolean admin = "ADMIN".equals(user.getRole());
        if (!admin && user.getMemberId() == null) return ResponseEntity.ok(List.of());
        List<Ad> ads = adRepository.findAll();
        if (!admin) {
            ads = ads.stream().filter(a -> user.getMemberId().equals(a.getMemberId())).toList();
        }
        Map<Long, Long> impByAd = toCountMap(impressionRepository.countGroupedByAd());
        Map<Long, Long> clkByAd = toCountMap(clickRepository.countGroupedByAd());
        List<Map<String, Object>> rows = new ArrayList<>();
        for (Ad ad : ads) {
            long imp = impByAd.getOrDefault(ad.getId(), 0L);
            long clk = clkByAd.getOrDefault(ad.getId(), 0L);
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
        Specification<Settlement> spec = settlementSpec(user, q);
        // 明细按最新在前：ID 倒序（新结算单排在最上面）
        Sort sort = Sort.by(Sort.Direction.DESC, "id");
        if (page == null) return ResponseEntity.ok(settlementRepository.findAll(spec, sort));
        int p = Math.max(0, page);
        int s = (size == null || size < 1) ? 10 : Math.min(size, 100);
        Page<Settlement> resultPage = settlementRepository.findAll(spec, PageRequest.of(p, s, sort));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", resultPage.getContent());
        result.put("total", resultPage.getTotalElements());
        result.put("page", p);
        result.put("size", s);
        return ResponseEntity.ok(result);
    }

    private Specification<Settlement> settlementSpec(PlatformUser user, String q) {
        boolean admin = "ADMIN".equals(user.getRole());
        if (!admin && user.getMemberId() == null) {
            return (root, query, cb) -> cb.disjunction();
        }
        Long mediaId = !admin ? user.getMemberId() : null;
        String needle = q == null || q.isBlank() ? null : q.trim().toLowerCase();
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (mediaId != null) ps.add(cb.equal(root.get("mediaMemberId"), mediaId));
            if (needle != null) {
                String like = "%" + needle + "%";
                ps.add(cb.or(
                    cb.like(cb.lower(cb.coalesce(root.<String>get("mediaName"), "")), like),
                    cb.like(cb.lower(cb.coalesce(root.<String>get("billingType"), "")), like)
                ));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }

    @GetMapping("/summary")
    public ResponseEntity<?> summary(@RequestHeader(value = "X-Token", required = false) String token) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER", "SLOT_PROVIDER", "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要投放商或媒体主权限"));

        List<Ad> allAds = adRepository.findAll();
        boolean advertiser = "ADVERTISER".equals(user.getRole());
        boolean provider = "SLOT_PROVIDER".equals(user.getRole());
        Long providerId = provider ? user.getMemberId() : null;

        List<Ad> ads;
        long imp;
        long clk;
        long settlementCount;
        double spend;
        if (advertiser) {
            if (user.getMemberId() == null) {
                ads = List.of(); imp = 0; clk = 0; settlementCount = 0; spend = 0;
            } else {
                Long mid = user.getMemberId();
                ads = allAds.stream().filter(a -> mid.equals(a.getMemberId())).toList();
                Set<Long> adIds = new HashSet<>();
                ads.forEach(a -> adIds.add(a.getId()));
                if (adIds.isEmpty()) {
                    imp = 0; clk = 0; settlementCount = 0; spend = 0;
                } else {
                    imp = impressionRepository.countByAdIdIn(adIds);
                    clk = clickRepository.countByAdIdIn(adIds);
                    settlementCount = settlementRepository.countByAdIdIn(adIds);
                    spend = settlementRepository.sumAmountByAdIdIn(adIds);
                }
            }
        } else if (provider) {
            if (providerId == null) {
                ads = List.of(); imp = 0; clk = 0; settlementCount = 0; spend = 0;
            } else {
                List<Long> adIds = settlementRepository.findAdIdsByMediaMemberId(providerId);
                Set<Long> adIdSet = new HashSet<>(adIds);
                ads = allAds.stream().filter(a -> adIdSet.contains(a.getId())).toList();
                imp = impressionRepository.countByMediaMemberId(providerId);
                clk = clickRepository.countByMediaMemberId(providerId);
                settlementCount = settlementRepository.countByMediaMemberId(providerId);
                spend = settlementRepository.sumAmountByMediaMemberId(providerId);
            }
        } else {
            ads = allAds;
            imp = impressionRepository.count();
            clk = clickRepository.count();
            settlementCount = settlementRepository.count();
            spend = settlementRepository.sumAllAmount();
        }
        long activeAds = ads.stream().filter(a -> "APPROVED".equals(a.getStatus())).count();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("impressions", imp);
        out.put("clicks", clk);
        out.put("ctr", imp == 0 ? 0 : Math.round((clk * 100.0 / imp) * 100) / 100.0);
        out.put("spend", Math.round(spend * 100) / 100.0);
        out.put("activeAds", activeAds);
        out.put("settlements", settlementCount);
        return ResponseEntity.ok(out);
    }

    @GetMapping("/timeseries")
    public ResponseEntity<?> timeseries(@RequestHeader(value = "X-Token", required = false) String token,
                                        @RequestParam(required = false, defaultValue = "7") Integer days) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER", "SLOT_PROVIDER", "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要投放商或媒体主权限"));
        int d = (days == null || days < 1) ? 7 : Math.min(days, 90);
        LocalDate startDate = LocalDate.now().minusDays(d - 1L);
        LocalDateTime start = LocalDateTime.of(startDate, LocalTime.MIN);

        List<Object[]> impRows;
        List<Object[]> clkRows;
        if ("SLOT_PROVIDER".equals(user.getRole())) {
            Long mid = user.getMemberId();
            if (mid == null) {
                impRows = List.of(); clkRows = List.of();
            } else {
                impRows = impressionRepository.countByDaySinceAndMedia(start, mid);
                clkRows = clickRepository.countByDaySinceAndMedia(start, mid);
            }
        } else if ("ADVERTISER".equals(user.getRole())) {
            Long mid = user.getMemberId();
            Set<Long> adIds = new HashSet<>();
            if (mid != null) {
                adRepository.findAll().stream().filter(a -> mid.equals(a.getMemberId())).forEach(a -> adIds.add(a.getId()));
            }
            if (adIds.isEmpty()) {
                impRows = List.of(); clkRows = List.of();
            } else {
                impRows = impressionRepository.countByDaySinceAndAdIds(start, adIds);
                clkRows = clickRepository.countByDaySinceAndAdIds(start, adIds);
            }
        } else {
            impRows = impressionRepository.countByDaySince(start);
            clkRows = clickRepository.countByDaySince(start);
        }

        Map<LocalDate, long[]> byDay = new TreeMap<>();
        for (int i = 0; i < d; i++) byDay.put(startDate.plusDays(i), new long[]{0, 0});
        mergeDayCounts(byDay, impRows, 0);
        mergeDayCounts(byDay, clkRows, 1);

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

    private void mergeDayCounts(Map<LocalDate, long[]> byDay, List<Object[]> rows, int idx) {
        for (Object[] row : rows) {
            if (row == null || row.length < 2 || row[0] == null) continue;
            LocalDate date = toLocalDate(row[0]);
            long count = row[1] == null ? 0 : ((Number) row[1]).longValue();
            long[] target = byDay.get(date);
            if (target != null) target[idx] += count;
        }
    }

    private static LocalDate toLocalDate(Object value) {
        if (value instanceof java.sql.Date d) return d.toLocalDate();
        if (value instanceof LocalDate d) return d;
        if (value instanceof LocalDateTime dt) return dt.toLocalDate();
        return LocalDate.parse(String.valueOf(value).substring(0, 10));
    }

    private static Map<Long, Long> toCountMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            if (row[0] != null && row[1] != null) map.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return map;
    }
}
