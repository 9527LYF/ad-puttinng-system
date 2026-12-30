package com.example.adplatform.controller;

import com.example.adplatform.entity.Member;
import com.example.adplatform.entity.PlatformSlot;
import com.example.adplatform.config.SlotPlacementCatalog;
import com.example.adplatform.repository.MemberRepository;
import com.example.adplatform.repository.PlatformSlotRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * 媒体后端同步广告位到平台（服务端调用，/api/media/slots/sync 已加入 SignatureFilter）。
 * 归属只信任 X-Api-Key 解析出的 MEDIA 会员，不信请求体。
 */
@RestController
@RequestMapping("/api/media/slots")
public class MediaSlotController {
    private final MemberRepository memberRepository;
    private final PlatformSlotRepository platformSlotRepository;

    public MediaSlotController(MemberRepository memberRepository, PlatformSlotRepository platformSlotRepository) {
        this.memberRepository = memberRepository;
        this.platformSlotRepository = platformSlotRepository;
    }

    @PostMapping("/sync")
    public ResponseEntity<?> sync(@RequestHeader(value = "X-Api-Key", required = false) String apiKey,
                                  @RequestBody(required = false) Map<String, Object> body) {
        Member media = apiKey == null ? null : memberRepository.findByApiKey(apiKey).orElse(null);
        if (media == null || !"MEDIA".equals(media.getType())) {
            return ResponseEntity.status(403).body(Map.of("error", "仅媒体会员可同步广告位"));
        }
        if (body == null) return ResponseEntity.badRequest().body(Map.of("error", "缺少广告位信息"));
        String slotKey = text(body.get("slotKey"));
        if (slotKey == null) return ResponseEntity.badRequest().body(Map.of("error", "slotKey 不能为空"));
        if (slotKey.length() > 64 || !slotKey.matches("[A-Za-z0-9_-]{1,64}")) {
            return ResponseEntity.badRequest().body(Map.of("error", "slotKey 格式无效"));
        }
        String name = text(body.get("name"));
        String size = text(body.get("size"));
        if (name == null || size == null) return ResponseEntity.badRequest().body(Map.of("error", "广告位名称与尺寸不能为空"));
        if (name.length() > 40 || size.length() > 20) return ResponseEntity.badRequest().body(Map.of("error", "广告位名称或尺寸过长"));
        Object placementObj = body.get("placement");
        String placementCheck = text(placementObj);
        if (placementCheck != null && !SlotPlacementCatalog.contains(placementCheck)) {
            return ResponseEntity.badRequest().body(Map.of("error", "placement 无效"));
        }
        boolean enabled = body.get("enabled") == null || Boolean.parseBoolean(String.valueOf(body.get("enabled")));

        PlatformSlot slot = platformSlotRepository.findBySlotKey(slotKey).orElse(null);
        if (slot != null && !media.getId().equals(slot.getMediaMemberId())) {
            return ResponseEntity.status(403).body(Map.of("error", "该广告位不属于当前媒体"));
        }
        if (slot == null) {
            slot = new PlatformSlot();
            slot.setSlotKey(slotKey);
            slot.setMediaMemberId(media.getId());
        }
        slot.setName(name);
        slot.setSize(size);
        if (body.containsKey("placement")) {
            String placement = text(body.get("placement"));
            if (placement != null && placement.length() > 40) {
                return ResponseEntity.badRequest().body(Map.of("error", "展示位置标识过长"));
            }
            slot.setPlacement(placement);
        }
        String canonicalSize = SlotPlacementCatalog.specFor(slot.getPlacement());
        slot.setSize(canonicalSize != null ? canonicalSize : size);
        slot.setEnabled(enabled);
        slot.setUpdatedAt(LocalDateTime.now());
        platformSlotRepository.save(slot);
        return ResponseEntity.ok(slot);
    }

    private static String text(Object value) {
        if (value == null) return null;
        String s = String.valueOf(value).trim();
        return s.isEmpty() ? null : s;
    }
}
