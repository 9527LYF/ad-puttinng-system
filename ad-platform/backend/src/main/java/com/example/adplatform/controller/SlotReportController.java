package com.example.adplatform.controller;

import com.example.adplatform.entity.PlatformSlot;
import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.repository.ClickRepository;
import com.example.adplatform.repository.ImpressionRepository;
import com.example.adplatform.repository.PlatformSlotRepository;
import com.example.adplatform.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/report")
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
        Long providerId = provider ? user.getMemberId() : null;
        if (provider && providerId == null) return ResponseEntity.ok(List.of());

        Map<SlotKey, long[]> bySlot = new HashMap<>();
        for (Object[] row : impressionRepository.countGroupedByMediaAndSlot()) {
            if (row == null || row.length < 3 || row[0] == null || row[1] == null) continue;
            Long mediaId = ((Number) row[0]).longValue();
            if (provider && !providerId.equals(mediaId)) continue;
            bySlot.computeIfAbsent(new SlotKey(mediaId, String.valueOf(row[1])), k -> new long[2])[0] +=
                ((Number) row[2]).longValue();
        }
        for (Object[] row : clickRepository.countGroupedByMediaAndSlot()) {
            if (row == null || row.length < 3 || row[0] == null || row[1] == null) continue;
            Long mediaId = ((Number) row[0]).longValue();
            if (provider && !providerId.equals(mediaId)) continue;
            bySlot.computeIfAbsent(new SlotKey(mediaId, String.valueOf(row[1])), k -> new long[2])[1] +=
                ((Number) row[2]).longValue();
        }

        List<SlotKey> keys = new ArrayList<>(bySlot.keySet());
        keys.sort(Comparator.comparing(SlotKey::mediaMemberId, Comparator.nullsLast(Long::compareTo))
            .thenComparing(SlotKey::slotId));
        Map<String, String> slotNames = new HashMap<>();
        for (PlatformSlot s : platformSlotRepository.findAll()) slotNames.put(s.getSlotKey(), s.getName());

        List<Map<String, Object>> rows = new ArrayList<>();
        for (SlotKey key : keys) {
            long[] counts = bySlot.get(key);
            long imps = counts[0];
            long clicks = counts[1];
            double ctr = imps == 0 ? 0 : Math.round((clicks * 100.0 / imps) * 100) / 100.0;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("slotId", key.slotId());
            row.put("slotName", slotNames.getOrDefault(key.slotId(), key.slotId()));
            row.put("impressions", imps);
            row.put("clicks", clicks);
            row.put("ctr", ctr);
            rows.add(row);
        }
        return ResponseEntity.ok(rows);
    }
}
