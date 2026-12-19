package com.example.adplatform.controller;

import com.example.adplatform.dto.AdResponse;
import com.example.adplatform.service.AdServeService;
import com.example.adplatform.service.IdentityService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/ads")
@CrossOrigin(origins = "*")
public class AdServeController {
    private final AdServeService adServeService;
    private final IdentityService identityService;

    public AdServeController(AdServeService adServeService, IdentityService identityService) {
        this.adServeService = adServeService;
        this.identityService = identityService;
    }

    @GetMapping("/serve")
    public ResponseEntity<?> serve(@RequestParam(defaultValue = "U001") String uid,
                                   @RequestParam(defaultValue = "") String slotId,
                                   @RequestParam(defaultValue = "") String token) {
        // 第三轮：广告位成为必填上下文（媒体前端从自己的广告位列表读取）
        if (slotId == null || slotId.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "slotId 不能为空"));
        }
        // 带 token 则以验签后的身份为准（登录用户）；非空但无效一律 401，空 token 才回退到 uid 演示路径
        String effectiveUid;
        String identifiedBy;
        if (token != null && !token.isBlank()) {
            String identity = identityService.resolveUid(token);
            if (identity == null) {
                return ResponseEntity.status(401).body(Map.of("error", "token 无效或已过期"));
            }
            effectiveUid = identity;
            identifiedBy = "token";
        } else {
            effectiveUid = uid;
            identifiedBy = "manual";
        }
        AdResponse ad = adServeService.serve(effectiveUid, slotId);
        if (ad == null) return ResponseEntity.ok(Map.of("ad", null, "uid", effectiveUid, "identifiedBy", identifiedBy));
        return ResponseEntity.ok(Map.of("ad", ad, "uid", effectiveUid, "identifiedBy", identifiedBy));
    }
}
