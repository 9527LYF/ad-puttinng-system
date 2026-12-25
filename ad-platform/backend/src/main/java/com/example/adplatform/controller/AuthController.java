package com.example.adplatform.controller;

import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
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
        try {
            PlatformUser user = authService.login(body.get("username"), body.get("password"));
            return ResponseEntity.ok(Map.of(
                "token", user.getToken(),
                "role", user.getRole(),
                "username", user.getUsername(),
                "memberId", user.getMemberId() == null ? "" : String.valueOf(user.getMemberId())
            ));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(401).body(Map.of("error", e.getMessage()));
        }
    }
}
