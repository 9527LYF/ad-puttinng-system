package com.example.adplatform.controller;

import com.example.adplatform.dto.AdResponse;
import com.example.adplatform.entity.Member;
import com.example.adplatform.entity.PlatformSlot;
import com.example.adplatform.repository.MemberRepository;
import com.example.adplatform.repository.PlatformSlotRepository;
import com.example.adplatform.service.AdServeService;
import com.example.adplatform.service.IdentityService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/ads")
public class AdServeController {
    private final AdServeService adServeService;
    private final IdentityService identityService;
    private final MemberRepository memberRepository;
    private final PlatformSlotRepository platformSlotRepository;

    public AdServeController(AdServeService adServeService, IdentityService identityService,
                             MemberRepository memberRepository, PlatformSlotRepository platformSlotRepository) {
        this.adServeService = adServeService;
        this.identityService = identityService;
        this.memberRepository = memberRepository;
        this.platformSlotRepository = platformSlotRepository;
    }

    @GetMapping("/serve")
    public ResponseEntity<?> serve(@RequestParam(defaultValue = "U001") String uid,
                                   @RequestParam(defaultValue = "") String slotId,
                                   @RequestParam(defaultValue = "") String token,
                                   @RequestHeader(value = "X-Token", required = false) String headerToken,
                                   @RequestHeader(value = "X-Api-Key", required = false) String mediaApiKey,
                                   @RequestParam(defaultValue = "") String excludeAdIds,
                                   @RequestParam(defaultValue = "") String contextTags) {
        // 第四阶段：广告位成为必填上下文（媒体前端从自己的广告位列表读取）
        if (slotId == null || slotId.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error", "slotId 不能为空"));
        }
        // 带 token 则以验签后的身份为准（登录用户），否则回退到 uid 参数（未登录演示）
        String effectiveUid;
        String identifiedBy;
        String candidateToken = (headerToken != null && !headerToken.isBlank()) ? headerToken : token;
        if (candidateToken != null && !candidateToken.isBlank()) {
            String identity = identityService.resolveUid(candidateToken);
            if (identity == null) {
                return ResponseEntity.status(401).body(Map.of("error", "token 无效或已过期"));
            }
            effectiveUid = identity;
            identifiedBy = "token";
        } else {
            effectiveUid = uid;
            identifiedBy = "manual";
        }

        // 第四阶段 4A：校验调用媒体与广告位登记归属；只有归属匹配且启用的广告位才能拿到广告
        Member media = mediaApiKey == null ? null : memberRepository.findByApiKey(mediaApiKey).orElse(null);
        if (media == null || !"MEDIA".equals(media.getType())) {
            return ResponseEntity.status(403).body(Map.of("error", "仅媒体会员可请求广告"));
        }
        PlatformSlot slot = platformSlotRepository.findBySlotKey(slotId).orElse(null);
        if (slot != null && !media.getId().equals(slot.getMediaMemberId())) {
            return ResponseEntity.status(403).body(Map.of("error", "该广告位不属于当前媒体"));
        }
        if (slot == null || !Boolean.TRUE.equals(slot.getEnabled())) {
            return ResponseEntity.ok(emptyAd(effectiveUid, identifiedBy, "slot_unavailable"));
        }

        Set<Long> excluded = new HashSet<>();
        if (excludeAdIds != null && !excludeAdIds.isBlank()) {
            for (String part : excludeAdIds.split(",")) {
                try { excluded.add(Long.parseLong(part.trim())); } catch (NumberFormatException ignored) {}
            }
        }
        AdResponse ad = adServeService.serve(effectiveUid, slotId, excluded, contextTags);
        if (ad == null) return ResponseEntity.ok(emptyAd(effectiveUid, identifiedBy, "no_eligible_ad"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ad", ad);
        out.put("uid", effectiveUid);
        out.put("identifiedBy", identifiedBy);
        return ResponseEntity.ok(out);
    }

    private static Map<String, Object> emptyAd(String uid, String identifiedBy, String reason) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ad", null);
        out.put("uid", uid);
        out.put("identifiedBy", identifiedBy);
        out.put("reason", reason);
        return out;
    }
}
