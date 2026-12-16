package com.example.adplatform.controller;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.Member;
import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.entity.UserInterest;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.MemberRepository;
import com.example.adplatform.service.AuthService;
import com.example.adplatform.service.InterestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
@CrossOrigin(origins = "*")
public class AdminController {
    private final MemberRepository memberRepository;
    private final AdRepository adRepository;
    private final InterestService interestService;
    private final AuthService authService;

    public AdminController(MemberRepository memberRepository, AdRepository adRepository,
                           InterestService interestService, AuthService authService) {
        this.memberRepository = memberRepository;
        this.adRepository = adRepository;
        this.interestService = interestService;
        this.authService = authService;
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
        if (page == null) return ResponseEntity.ok(all);
        int p = Math.max(0, page);
        int s = (size == null || size < 1) ? 10 : Math.min(size, 100);
        int from = Math.min(p * s, all.size());
        int to = Math.min(from + s, all.size());
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("content", all.subList(from, to));
        result.put("total", all.size());
        result.put("page", p);
        result.put("size", s);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/members")
    public ResponseEntity<?> addMember(@RequestHeader(value = "X-Token", required = false) String token,
                                       @RequestBody Map<String, String> body) {
        if (!isAdmin(token)) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        Member m = new Member(body.get("name"), body.get("type"), body.get("apiKey"), body.get("secret"));
        return ResponseEntity.ok(memberRepository.save(m));
    }

    @DeleteMapping("/members/{id}")
    public ResponseEntity<?> deleteMember(@RequestHeader(value = "X-Token", required = false) String token,
                                          @PathVariable Long id) {
        if (!isAdmin(token)) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        memberRepository.deleteById(id);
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
        if (!isAdmin(token)) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        String tag = String.valueOf(body.get("tag"));
        double weight = Double.parseDouble(String.valueOf(body.get("weight")));
        String operator = body.get("operator") == null ? null : String.valueOf(body.get("operator"));
        String reason = body.get("reason") == null ? null : String.valueOf(body.get("reason"));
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
}
