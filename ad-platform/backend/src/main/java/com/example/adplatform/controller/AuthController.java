package com.example.adplatform.controller;

import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.service.AuthService;
import com.example.adplatform.service.AuthThrottleService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final AuthThrottleService throttleService;

    public AuthController(AuthService authService, AuthThrottleService throttleService) {
        this.authService = authService;
        this.throttleService = throttleService;
    }

    /** 第三轮：供电商商家登录门 / 其他站校验平台账号 token 的轻量接口（只增）。 */
    @GetMapping("/me")
    public ResponseEntity<?> me(@RequestHeader(value = "X-Token", required = false) String token) {
        PlatformUser user = authService.requireRole(token, "ADMIN", "ADVERTISER", "SLOT_PROVIDER");
        if (user == null) return ResponseEntity.status(401).body(Map.of("error", "未登录或登录已失效"));
        return ResponseEntity.ok(Map.of(
            "ok", true,
            "username", user.getUsername(),
            "role", user.getRole(),
            "memberId", user.getMemberId() == null ? "" : String.valueOf(user.getMemberId())
        ));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@RequestHeader(value = "X-Token", required = false) String token) {
        authService.logout(token);
        return ResponseEntity.ok(Map.of("ok", true));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> body) {
        String username = body.get("username") == null ? "" : body.get("username").trim();
        String password = body.get("password") == null ? "" : body.get("password");
        long retryAfter = throttleService.beginLoginAttempt(username);
        if (retryAfter > 0) {
            return ResponseEntity.status(429).header("Retry-After", String.valueOf(retryAfter))
                .body(Map.of("error", "登录失败次数过多，请稍后再试"));
        }
        try {
            PlatformUser user = authService.login(username, password);
            throttleService.recordLoginSuccess(username);
            return ResponseEntity.ok(Map.of(
                "token", user.getToken(),
                "role", user.getRole(),
                "username", user.getUsername(),
                "memberId", user.getMemberId() == null ? "" : String.valueOf(user.getMemberId())
            ));
        } catch (IllegalArgumentException e) {
            throttleService.recordLoginFailure(username);
            return ResponseEntity.status(401).body(Map.of("error", e.getMessage()));
        }
    }
}
