package com.example.adplatform.controller;

import com.example.adplatform.service.IdentityService;
import com.example.adplatform.service.InterestService;
import com.example.adplatform.service.InterestTagCatalogService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/identity")
@CrossOrigin(origins = "*")
public class IdentityController {
    private final IdentityService identityService;
    private final InterestService interestService;
    private final InterestTagCatalogService tagCatalogService;

    public IdentityController(IdentityService identityService, InterestService interestService,
                              InterestTagCatalogService tagCatalogService) {
        this.identityService = identityService;
        this.interestService = interestService;
        this.tagCatalogService = tagCatalogService;
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody Map<String, String> body) {
        try {
            String token = identityService.register(body.get("username"), body.get("password"));
            String uid = identityService.resolveUid(token);
            return ResponseEntity.ok(Map.of("ok", true, "token", token, "uid", uid,
                "username", identityService.usernameOfUid(uid)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
        }
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> body) {
        try {
            String token = identityService.login(body.get("username"), body.get("password"));
            String uid = identityService.resolveUid(token);
            return ResponseEntity.ok(Map.of("ok", true, "token", token, "uid", uid,
                "username", identityService.usernameOfUid(uid)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
        }
    }

    /** 供其他站/前端验签解析 uid */
    @GetMapping("/resolve")
    public ResponseEntity<?> resolve(@RequestParam(defaultValue = "") String token) {
        String uid = identityService.resolveUid(token);
        if (uid == null) return ResponseEntity.status(401).body(Map.of("ok", false, "error", "无效身份"));
        return ResponseEntity.ok(Map.of("ok", true, "uid", uid));
    }

    /** 恢复登录态：用 token 取当前用户的 uid + 账号名 */
    @GetMapping("/me")
    public ResponseEntity<?> me(@RequestParam(defaultValue = "") String token) {
        String uid = identityService.resolveUid(token);
        if (uid == null) return ResponseEntity.status(401).body(Map.of("ok", false, "error", "无效身份"));
        return ResponseEntity.ok(Map.of("ok", true, "uid", uid, "username", identityService.usernameOfUid(uid)));
    }

    /** 管理后台用：列出所有注册用户（账号名 + uid） */
    @GetMapping("/users")
    public ResponseEntity<?> users() {
        return ResponseEntity.ok(identityService.listUsers());
    }

    /** 新用户引导可选标签：与广告主真实标签目录同源，只返回聚合结果。 */
    @GetMapping("/interest-options")
    public ResponseEntity<?> interestOptions() {
        return ResponseEntity.ok(tagCatalogService.onboardingTagOptions());
    }

    /**
     * 注册成功后的可选兴趣引导：可跳过，不进此接口；
     * 仅允许没有兴趣记录的消费者初始化（权重 1.0），不覆盖已有画像。
     */
    @PostMapping("/onboarding")
    public ResponseEntity<?> onboarding(@RequestBody(required = false) Map<String, Object> body) {
        if (body == null) return ResponseEntity.badRequest().body(Map.of("ok", false, "error", "请求参数缺失"));
        String token = body.get("token") == null ? null : String.valueOf(body.get("token"));
        String uid = identityService.resolveUid(token);
        if (uid == null) return ResponseEntity.status(401).body(Map.of("ok", false, "error", "无效身份"));

        Object rawTags = body.get("tags");
        if (!(rawTags instanceof List<?> tagList) || tagList.isEmpty() || tagList.size() > 10) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", "请选择 1–10 个真实兴趣标签"));
        }
        LinkedHashSet<String> tags = new LinkedHashSet<>();
        for (Object raw : tagList) {
            if (!(raw instanceof String value)) {
                return ResponseEntity.badRequest().body(Map.of("ok", false, "error", "兴趣标签格式不正确"));
            }
            String tag = value.trim();
            if (tag.isEmpty() || tag.length() > 20 || tag.indexOf('?') >= 0 || !tags.add(tag)) {
                return ResponseEntity.badRequest().body(Map.of("ok", false, "error", "兴趣标签无效或重复"));
            }
        }
        Set<String> allowed = new HashSet<>();
        for (Map<String, Object> row : tagCatalogService.onboardingTagOptions()) {
            allowed.add(String.valueOf(row.get("tag")));
        }
        if (!allowed.containsAll(tags)) {
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", "只能选择系统真实兴趣标签"));
        }
        List<String> selected = new ArrayList<>(tags);
        if (!interestService.onboard(uid, selected)) {
            return ResponseEntity.status(409).body(Map.of("ok", false, "error", "该账号已有兴趣标签"));
        }
        return ResponseEntity.ok(Map.of("ok", true, "tags", selected));
    }
}
