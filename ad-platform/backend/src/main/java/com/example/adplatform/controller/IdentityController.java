package com.example.adplatform.controller;

import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.service.AuthService;
import com.example.adplatform.service.AuthThrottleService;
import com.example.adplatform.service.IdentityService;
import com.example.adplatform.service.InterestService;
import com.example.adplatform.service.InterestTagCatalogService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.servlet.http.HttpServletRequest;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/identity")
public class IdentityController {
    private final IdentityService identityService;
    private final InterestService interestService;
    private final InterestTagCatalogService tagCatalogService;
    private final AuthService authService;
    private final AuthThrottleService throttleService;

    public IdentityController(IdentityService identityService, InterestService interestService,
                              InterestTagCatalogService tagCatalogService, AuthService authService,
                              AuthThrottleService throttleService) {
        this.identityService = identityService;
        this.interestService = interestService;
        this.tagCatalogService = tagCatalogService;
        this.authService = authService;
        this.throttleService = throttleService;
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody Map<String, String> body, HttpServletRequest request) {
        String ip = AuthThrottleService.clientIp(request);
        long retryAfter = throttleService.registrationRetryAfterSeconds(ip);
        if (retryAfter > 0) {
            return ResponseEntity.status(429).header("Retry-After", String.valueOf(retryAfter))
                .body(Map.of("ok", false, "error", "注册过于频繁，请稍后再试"));
        }
        if (!throttleService.tryAcquireRegistration(ip)) {
            return ResponseEntity.status(429).header("Retry-After", "60")
                .body(Map.of("ok", false, "error", "注册过于频繁，请稍后再试"));
        }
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
        String username = body.get("username") == null ? "" : body.get("username").trim();
        String password = body.get("password") == null ? "" : body.get("password");
        long retryAfter = throttleService.beginLoginAttempt(username);
        if (retryAfter > 0) {
            return ResponseEntity.status(429).header("Retry-After", String.valueOf(retryAfter))
                .body(Map.of("ok", false, "error", "登录失败次数过多，请稍后再试"));
        }
        try {
            String token = identityService.login(username, password);
            throttleService.recordLoginSuccess(username);
            String uid = identityService.resolveUid(token);
            return ResponseEntity.ok(Map.of("ok", true, "token", token, "uid", uid,
                "username", identityService.usernameOfUid(uid)));
        } catch (IllegalArgumentException e) {
            throttleService.recordLoginFailure(username);
            return ResponseEntity.badRequest().body(Map.of("ok", false, "error", e.getMessage()));
        }
    }

    /** 供其他站/前端验签解析 uid；token 只从 X-Token Header 读取，避免进入 URL。 */
    @GetMapping("/resolve")
    public ResponseEntity<?> resolve(@RequestHeader(value = "X-Token", required = false) String headerToken) {
        String uid = identityService.resolveUid(headerToken);
        if (uid == null) return ResponseEntity.status(401).body(Map.of("ok", false, "error", "无效身份"));
        return ResponseEntity.ok(Map.of("ok", true, "uid", uid));
    }

    /** 恢复登录态：token 只从 X-Token Header 读取，避免进入 URL。 */
    @GetMapping("/me")
    public ResponseEntity<?> me(@RequestHeader(value = "X-Token", required = false) String headerToken) {
        String uid = identityService.resolveUid(headerToken);
        if (uid == null) return ResponseEntity.status(401).body(Map.of("ok", false, "error", "无效身份"));
        return ResponseEntity.ok(Map.of("ok", true, "uid", uid, "username", identityService.usernameOfUid(uid)));
    }

    /** 新接口：token 放请求体，避免出现在 URL/访问日志。 */
    @PostMapping("/me")
    public ResponseEntity<?> mePost(@RequestBody(required = false) Map<String, Object> body,
                                    @RequestHeader(value = "X-Token", required = false) String headerToken) {
        String bodyToken = body == null || body.get("token") == null ? null : String.valueOf(body.get("token"));
        String uid = identityService.resolveUid(prefer(headerToken, bodyToken));
        if (uid == null) return ResponseEntity.status(401).body(Map.of("ok", false, "error", "无效身份"));
        return ResponseEntity.ok(Map.of("ok", true, "uid", uid, "username", identityService.usernameOfUid(uid)));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@RequestBody(required = false) Map<String, Object> body,
                                    @RequestHeader(value = "X-Token", required = false) String headerToken) {
        String bodyToken = body == null || body.get("token") == null ? null : String.valueOf(body.get("token"));
        boolean ok = identityService.logout(prefer(headerToken, bodyToken));
        return ResponseEntity.ok(Map.of("ok", true, "loggedOut", ok));
    }

    /** 管理后台用：仅平台管理员可列出注册用户（账号名 + uid）。 */
    @GetMapping("/users")
    public ResponseEntity<?> users(@RequestHeader(value = "X-Token", required = false) String headerToken) {
        PlatformUser admin = authService.requireRole(headerToken, "ADMIN");
        if (admin == null) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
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
    public ResponseEntity<?> onboarding(@RequestBody(required = false) Map<String, Object> body,
                                        @RequestHeader(value = "X-Token", required = false) String headerToken) {
        if (body == null) return ResponseEntity.badRequest().body(Map.of("ok", false, "error", "请求参数缺失"));
        String rawToken = body.get("token") == null ? null : String.valueOf(body.get("token"));
        String uid = identityService.resolveUid(prefer(headerToken, rawToken));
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

    private static String prefer(String header, String fallback) {
        return header != null && !header.isBlank() ? header : fallback;
    }
}
