package com.example.ecommerce.controller;

import com.example.ecommerce.config.PlatformIdentity;
import com.example.ecommerce.entity.BrowseEvent;
import com.example.ecommerce.service.BrowseService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class BrowseController {
    private final BrowseService browseService;
    private final PlatformIdentity platformIdentity;

    public BrowseController(BrowseService browseService, PlatformIdentity platformIdentity) {
        this.browseService = browseService;
        this.platformIdentity = platformIdentity;
    }

    /**
     * 浏览上报必须登录：uid 只取平台 token 验签结果，不再信任请求体里的 uid（防止匿名代任意用户刷兴趣）。
     */
    @PostMapping("/browse")
    public ResponseEntity<?> browse(@RequestHeader(value = "X-Token", required = false) String headerToken,
                                    @RequestBody Map<String, Object> body) {
        if (body == null) return ResponseEntity.badRequest().body(Map.of("error", "请求参数缺失"));
        String token = headerToken != null && !headerToken.isBlank() ? headerToken
            : (body.get("token") == null ? "" : String.valueOf(body.get("token")).trim());
        Map<String, String> who = platformIdentity.verify(token);
        if (who == null || who.get("uid") == null || who.get("uid").isBlank()) {
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }
        String uid = who.get("uid");
        Object pid = body.get("productId");
        if (pid == null) return ResponseEntity.badRequest().body(Map.of("error", "productId required"));
        long productId;
        try {
            productId = Long.parseLong(pid.toString().trim());
        } catch (NumberFormatException e) {
            return ResponseEntity.badRequest().body(Map.of("error", "productId invalid"));
        }
        try {
            BrowseEvent event = browseService.record(uid, productId, token);
            return ResponseEntity.ok(Map.of("ok", true, "eventId", event.getId(), "synced", event.getSynced()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
    }

    /** 浏览历史：必须带有效登录 token，只返回 token 对应用户的历史。 */
    @GetMapping("/browse/history")
    public ResponseEntity<?> history(@RequestParam(defaultValue = "U001") String uid,
                                     @RequestParam(required = false) Integer page,
                                     @RequestParam(required = false) Integer size,
                                     @RequestParam(defaultValue = "") String token,
                                     @RequestHeader(value = "X-Token", required = false) String headerToken) {
        String candidate = headerToken != null && !headerToken.isBlank() ? headerToken : token;
        Map<String, String> who = platformIdentity.verify(candidate);
        if (who == null) return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        String resolvedUid = who.get("uid");
        if (page == null) return ResponseEntity.ok(browseService.history(resolvedUid));
        int s = (size == null || size < 1) ? 10 : Math.min(size, 100);
        return ResponseEntity.ok(browseService.historyPage(resolvedUid, page, s));
    }
}
