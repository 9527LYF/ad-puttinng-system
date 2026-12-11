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
    public ResponseEntity<?> members(@RequestHeader(value = "X-Token", required = false) String token) {
        if (!isAdmin(token)) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        return ResponseEntity.ok(memberRepository.findAll());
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
        interestService.setWeight(uid, tag, weight);
        return ResponseEntity.ok(Map.of("ok", true, "uid", uid, "tag", tag, "weight", weight));
    }
}
