package com.example.adplatform.controller;

import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.service.AuthService;
import com.example.adplatform.service.InterestTagCatalogService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 4B 验收反馈：创建广告的「定向标签」从手工输入改成真实兴趣标签下拉选项。
 * 只读聚合 user_interest，不暴露单个用户，不修改标签数据。
 */
@RestController
@RequestMapping("/api/advertiser")
@CrossOrigin(origins = "*")
public class AdvertiserTagsController {
    private final AuthService authService;
    private final InterestTagCatalogService tagCatalogService;

    public AdvertiserTagsController(AuthService authService, InterestTagCatalogService tagCatalogService) {
        this.authService = authService;
        this.tagCatalogService = tagCatalogService;
    }

    @GetMapping("/tags")
    public ResponseEntity<?> tags(@RequestHeader(value = "X-Token", required = false) String token) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER", "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要投放商权限"));
        return ResponseEntity.ok(tagCatalogService.tagOptions());
    }
}
