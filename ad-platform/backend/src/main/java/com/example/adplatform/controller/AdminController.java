package com.example.adplatform.controller;

import com.example.adplatform.dto.AdScoreBreakdown;
import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.Member;
import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.entity.UserInterest;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.MemberRepository;
import com.example.adplatform.repository.PlatformSlotRepository;
import com.example.adplatform.repository.PlatformUserRepository;
import com.example.adplatform.repository.SettlementRepository;
import com.example.adplatform.service.AdScoreCalculator;
import com.example.adplatform.service.AuthService;
import com.example.adplatform.service.InterestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final MemberRepository memberRepository;
    private final AdRepository adRepository;
    private final InterestService interestService;
    private final AuthService authService;
    private final PlatformUserRepository platformUserRepository;
    private final PlatformSlotRepository platformSlotRepository;
    private final SettlementRepository settlementRepository;

    public AdminController(MemberRepository memberRepository, AdRepository adRepository,
                           InterestService interestService, AuthService authService,
                           PlatformUserRepository platformUserRepository,
                           PlatformSlotRepository platformSlotRepository,
                           SettlementRepository settlementRepository) {
        this.memberRepository = memberRepository;
        this.adRepository = adRepository;
        this.interestService = interestService;
        this.authService = authService;
        this.platformUserRepository = platformUserRepository;
        this.platformSlotRepository = platformSlotRepository;
        this.settlementRepository = settlementRepository;
    }

    private boolean isAdmin(String token) {
        return authService.requireRole(token, "ADMIN") != null;
    }

    @GetMapping("/members")
    public ResponseEntity<?> members(@RequestHeader(value = "X-Token", required = false) String token,
                                     @RequestParam(required = false) String q,
                                     @RequestParam(required = false) Integer page,
                                     @RequestParam(required = false) Integer size) {
        if (!isAdmin(token)) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        List<Member> all = memberRepository.findAll();
        if (q != null && !q.isBlank()) {
            String needle = q.trim().toLowerCase();
            all = all.stream().filter(m ->
                (m.getName() != null && m.getName().toLowerCase().contains(needle)) ||
                (m.getType() != null && m.getType().toLowerCase().contains(needle))
            ).toList();
        }
        // 不传 page 时返回全量，兼容旧前端调用（只增不减）
        List<Map<String, Object>> views = all.stream().map(AdminController::memberView).toList();
        if (page == null) return ResponseEntity.ok(views);
        int p = Math.max(0, page);
        int s = (size == null || size < 1) ? 10 : Math.min(size, 100);
        int from = Math.min(p * s, views.size());
        int to = Math.min(from + s, views.size());
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("content", views.subList(from, to));
        result.put("total", views.size());
        result.put("page", p);
        result.put("size", s);
        return ResponseEntity.ok(result);
    }

    private static Map<String, Object> memberView(Member m) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", m.getId());
        row.put("name", m.getName());
        row.put("type", m.getType());
        row.put("apiKey", maskApiKey(m.getApiKey()));
        return row;
    }

    /** 会员列表只展示掩码后的 API Key，避免管理员页面或日志暴露完整接入凭证。 */
    private static String maskApiKey(String apiKey) {
        if (apiKey == null || apiKey.isEmpty()) return "";
        if (apiKey.length() <= 8) return "****";
        return apiKey.substring(0, 4) + "****" + apiKey.substring(apiKey.length() - 4);
    }

    @PostMapping("/members")
    public ResponseEntity<?> addMember(@RequestHeader(value = "X-Token", required = false) String token,
                                       @RequestBody Map<String, String> body) {
        if (!isAdmin(token)) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        String name = body.get("name") == null ? "" : body.get("name").trim();
        String type = body.get("type") == null ? "" : body.get("type").trim().toUpperCase();
        String apiKey = body.get("apiKey") == null ? "" : body.get("apiKey").trim();
        String secret = body.get("secret") == null ? "" : body.get("secret").trim();
        if (name.isEmpty() || apiKey.isEmpty() || secret.isEmpty()
            || !(java.util.Set.of("ECOMMERCE", "MEDIA").contains(type))) {
            return ResponseEntity.badRequest().body(Map.of("error", "会员名称、类型（ECOMMERCE/MEDIA）、apiKey、secret 必填"));
        }
        if (memberRepository.findByApiKey(apiKey).isPresent()) {
            return ResponseEntity.status(409).body(Map.of("error", "apiKey 已存在"));
        }
        Member saved = memberRepository.save(new Member(name, type, apiKey, secret));
        return ResponseEntity.ok(memberView(saved));
    }

    @DeleteMapping("/members/{id}")
    public ResponseEntity<?> deleteMember(@RequestHeader(value = "X-Token", required = false) String token,
                                          @PathVariable Long id) {
        if (!isAdmin(token)) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        Member member = memberRepository.findById(id).orElse(null);
        if (member == null) return ResponseEntity.status(404).body(Map.of("error", "会员不存在"));
        if (id <= 3L
            || platformUserRepository.existsByMemberId(id)
            || platformSlotRepository.existsByMediaMemberId(id)
            || settlementRepository.existsByMediaMemberId(id)
            || adRepository.existsByMemberId(id)) {
            return ResponseEntity.status(409)
                .body(Map.of("error", "内置或已被账号/广告位/结算引用的会员不可删除，请保留其凭证或停用相关接入"));
        }
        memberRepository.delete(member);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @GetMapping("/ads/pending")
    public ResponseEntity<?> pendingAds(@RequestHeader(value = "X-Token", required = false) String token) {
        if (!isAdmin(token)) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        return ResponseEntity.ok(adRepository.findByStatus("PENDING"));
    }

    @GetMapping("/ads/all")
    public ResponseEntity<?> allAds(@RequestHeader(value = "X-Token", required = false) String token) {
        if (!isAdmin(token)) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        return ResponseEntity.ok(adRepository.findAll());
    }

    @PostMapping("/ads/{id}/review")
    public ResponseEntity<?> review(@RequestHeader(value = "X-Token", required = false) String token,
                                    @PathVariable Long id, @RequestBody Map<String, String> body) {
        if (!isAdmin(token)) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        Ad ad = adRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("广告不存在"));
        boolean approve = Boolean.parseBoolean(body.getOrDefault("approve", "false"));
        ad.setStatus(approve ? "APPROVED" : "REJECTED");
        ad.setRejectReason(approve ? null : body.getOrDefault("reason", "未说明"));
        return ResponseEntity.ok(adRepository.save(ad));
    }

    @GetMapping("/users/{uid}/interests")
    public ResponseEntity<?> interests(@RequestHeader(value = "X-Token", required = false) String token,
                                       @PathVariable String uid) {
        if (!isAdmin(token)) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        List<UserInterest> list = interestService.allInterests(uid);
        return ResponseEntity.ok(list);
    }

    @PostMapping("/users/{uid}/interests")
    public ResponseEntity<?> setInterest(@RequestHeader(value = "X-Token", required = false) String token,
                                         @PathVariable String uid, @RequestBody Map<String, Object> body) {
        PlatformUser admin = authService.requireRole(token, "ADMIN");
        if (admin == null) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        Object rawTag = body == null ? null : body.get("tag");
        String tag = rawTag == null ? "" : String.valueOf(rawTag).trim();
        if (tag.isEmpty() || tag.length() > 20 || tag.indexOf('?') >= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "标签无效（1-20 字）"));
        }
        Object rawWeight = body.get("weight");
        double weight;
        try {
            weight = Double.parseDouble(String.valueOf(rawWeight).trim());
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of("error", "权重格式无效"));
        }
        if (!Double.isFinite(weight) || weight < 0.1 || weight > 10.0) {
            return ResponseEntity.badRequest().body(Map.of("error", "权重需在 0.1–10 之间"));
        }
        String operator = admin.getUsername();
        Object rawReason = body.get("reason");
        String reason = rawReason == null ? null : String.valueOf(rawReason).trim();
        if (reason != null && reason.length() > 200) {
            return ResponseEntity.badRequest().body(Map.of("error", "理由不超过 200 字"));
        }
        interestService.setWeight(uid, tag, weight, operator, reason);
        return ResponseEntity.ok(Map.of("ok", true, "uid", uid, "tag", tag, "weight", weight));
    }

    /** 新增：兴趣标签人工变更审计日志（只增接口，不影响原端点） */
    @GetMapping("/users/{uid}/interests/audits")
    public ResponseEntity<?> interestAudits(@RequestHeader(value = "X-Token", required = false) String token,
                                            @PathVariable String uid) {
        if (!isAdmin(token)) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        return ResponseEntity.ok(interestService.audits(uid));
    }

    /**
     * 用户档案页广告评分试算：只读，不写投放日志、不模拟同页去重/频控。
     * 返回原始分（展示）和归一化分（实际排序口径），与 AdServeService 共用 AdScoreCalculator。
     */
    @GetMapping("/users/{uid}/score-preview")
    public ResponseEntity<?> scorePreview(@RequestHeader(value = "X-Token", required = false) String token,
                                          @PathVariable String uid,
                                          @RequestParam(value = "contextTag", required = false) String contextTag) {
        if (!isAdmin(token)) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));

        List<UserInterest> interests = interestService.allInterests(uid);
        Set<String> contextTags = AdScoreCalculator.parseContextTags(contextTag);
        List<AdScoreBreakdown> scored = AdScoreCalculator.scoreAll(
            AdScoreCalculator.candidatePool(adRepository.findByStatus("APPROVED")), interests, contextTags);
        boolean anyRelevant = scored.stream().anyMatch(AdScoreBreakdown::isRelevant);

        List<AdScoreBreakdown> ordered = new ArrayList<>(scored);
        if (anyRelevant) {
            ordered.sort(Comparator
                .comparingInt((AdScoreBreakdown row) -> row.isRelevant() ? 0 : 1)
                .thenComparing(Comparator.comparingDouble(AdScoreBreakdown::getTotalScore).reversed())
                .thenComparing(row -> row.getAd().getId(), Comparator.nullsLast(Long::compareTo)));
        } else {
            ordered.sort(Comparator.comparing(row -> row.getAd().getId(), Comparator.nullsLast(Long::compareTo)));
        }

        List<Map<String, Object>> candidates = new ArrayList<>();
        for (AdScoreBreakdown row : ordered) {
            Ad ad = row.getAd();
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("adId", ad.getId());
            item.put("title", ad.getTitle());
            item.put("billingType", ad.getBillingType());
            item.put("budget", ad.getBudget());
            item.put("bidPrice", ad.getBidPrice());
            item.put("interestRaw", row.getInterestRaw());
            item.put("interestNorm", row.getInterestNorm());
            item.put("matchedInterests", row.getMatchedInterests());
            item.put("contextRaw", row.getContextRaw());
            item.put("contextNorm", row.getContextNorm());
            item.put("matchedContextTags", row.getMatchedContextTags());
            item.put("bidRaw", row.getBidRaw());
            item.put("bidNorm", row.getBidNorm());
            item.put("totalScore", row.getTotalScore());
            item.put("interestHit", row.isInterestHit());
            item.put("contextHit", row.isContextHit());
            item.put("relevant", row.isRelevant());
            item.put("matchReason", row.getMatchReason());
            candidates.add(item);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("uid", uid);
        out.put("contextTag", String.join(",", contextTags));
        out.put("scoringMode", anyRelevant ? "RELEVANT" : "EXPLORATION");
        out.put("candidates", candidates);
        return ResponseEntity.ok(out);
    }
}
