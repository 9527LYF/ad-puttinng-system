package com.example.adplatform.controller;

import com.example.adplatform.entity.Click;
import com.example.adplatform.entity.Impression;
import com.example.adplatform.entity.PlatformSlot;
import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.repository.ClickRepository;
import com.example.adplatform.repository.ImpressionRepository;
import com.example.adplatform.repository.PlatformSlotRepository;
import com.example.adplatform.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 4B：广告位效果报表。按 (mediaMemberId, slotId) 聚合现有曝光/点击事件，
 * 归属沿用事件写入时的 mediaMemberId；媒体主只看到本媒体，管理员看全部。
 * 不新建聚合表，不改动既有报表接口。
 */
@RestController
@RequestMapping("/api/report")
@CrossOrigin(origins = "*")
public class SlotReportController {
    private final AuthService authService;
    private final ImpressionRepository impressionRepository;
    private final ClickRepository clickRepository;
    private final PlatformSlotRepository platformSlotRepository;

    public SlotReportController(AuthService authService, ImpressionRepository impressionRepository,
                                ClickRepository clickRepository, PlatformSlotRepository platformSlotRepository) {
        this.authService = authService;
        this.impressionRepository = impressionRepository;
        this.clickRepository = clickRepository;
        this.platformSlotRepository = platformSlotRepository;
    }

    private record SlotKey(Long mediaMemberId, String slotId) {}

    @GetMapping("/slots")
    public ResponseEntity<?> slotReport(@RequestHeader(value = "X-Token", required = false) String token) {
        PlatformUser user = authService.requireRole(token, "SLOT_PROVIDER", "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要广告位提供者权限"));
        boolean provider = "SLOT_PROVIDER".equals(user.getRole());
        final Long providerId = provider ? user.getMemberId() : null;
        if (provider && providerId == null) return ResponseEntity.ok(List.of());

        Map<SlotKey, long[]> bySlot = new HashMap<>();
        for (Impression e : impressionRepository.findAll()) {
            if (e.getSlotId() == null || e.getSlotId().isBlank()) continue;
            // 只统计有媒体归属的事件；旧的无 mediaMemberId 事件无法归属任何媒体，不进入广告位效果表
            if (e.getMediaMemberId() == null) continue;
            if (provider && !providerId.equals(e.getMediaMemberId())) continue;
            bySlot.computeIfAbsent(new SlotKey(e.getMediaMemberId(), e.getSlotId()), k -> new long[2])[0]++;
        }
        for (Click e : clickRepository.findAll()) {
            if (e.getSlotId() == null || e.getSlotId().isBlank()) continue;
            if (e.getMediaMemberId() == null) continue;
            if (provider && !providerId.equals(e.getMediaMemberId())) continue;
            bySlot.computeIfAbsent(new SlotKey(e.getMediaMemberId(), e.getSlotId()), k -> new long[2])[1]++;
        }

        List<SlotKey> keys = new ArrayList<>(bySlot.keySet());
        keys.sort(Comparator.comparing(SlotKey::mediaMemberId, Comparator.nullsLast(Long::compareTo))
            .thenComparing(SlotKey::slotId));
        Map<String, String> toSlotName = new HashMap<>();
        for (PlatformSlot s : platformSlotRepository.findAll()) toSlotName.put(s.getSlotKey(), s.getName());

        List<Map<String, Object>> rows = new ArrayList<>();
        for (SlotKey key : keys) {
            long[] counts = bySlot.get(key);
            long impressions = counts[0];
            long clicks = counts[1];
            double ctr = impressions == 0 ? 0 : Math.round((clicks * 100.0 / impressions) * 100) / 100.0;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("slotId", key.slotId());
            row.put("slotName", toSlotName.getOrDefault(key.slotId(), key.slotId()));
            row.put("impressions", impressions);
            row.put("clicks", clicks);
            row.put("ctr", ctr);
            rows.add(row);
        }
        return ResponseEntity.ok(rows);
    }
}
