package com.example.adplatform.controller;

import com.example.adplatform.service.IdentityService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/identity")
@CrossOrigin(origins = "*")
public class IdentityController {
    private final IdentityService identityService;

    public IdentityController(IdentityService identityService) {
        this.identityService = identityService;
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
}
