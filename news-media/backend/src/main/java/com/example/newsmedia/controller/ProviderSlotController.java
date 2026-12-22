package com.example.newsmedia.controller;

import com.example.newsmedia.config.ProviderAuth;
import com.example.newsmedia.config.SlotPlatformSync;
import com.example.newsmedia.entity.AdSlot;
import com.example.newsmedia.repository.AdSlotRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 第四阶段 4A：新闻媒体主（provider，memberId=2）的广告位管理。
 * 写操作成功后同步登记到平台；不提供删除，用停用保留历史投放口径。
 */
@RestController
@RequestMapping("/api/provider/slots")
@CrossOrigin(origins = "*")
public class ProviderSlotController {
    private static final String DEFAULT_PLACEMENT = "home-top";
    private static final Set<String> PLACEMENTS = Set.of("home-top", "home-right");

    private final AdSlotRepository slotRepository;
    private final ProviderAuth providerAuth;
    private final SlotPlatformSync slotPlatformSync;

    public ProviderSlotController(AdSlotRepository slotRepository, ProviderAuth providerAuth,
                                  SlotPlatformSync slotPlatformSync) {
        this.slotRepository = slotRepository;
        this.providerAuth = providerAuth;
        this.slotPlatformSync = slotPlatformSync;
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestHeader(value = "X-Token", required = false) String token) {
        ProviderAuth.Result auth = providerAuth.authorize(token);
        if (auth.status() != ProviderAuth.Status.OK) return authError(auth);
        List<AdSlot> slots = slotRepository.findAll().stream()
            .sorted(Comparator.comparing(AdSlot::getId)).toList();
        return ResponseEntity.ok(slots);
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestHeader(value = "X-Token", required = false) String token,
                                    @RequestBody(required = false) Map<String, Object> body) {
        ProviderAuth.Result auth = providerAuth.authorize(token);
        if (auth.status() != ProviderAuth.Status.OK) return authError(auth);
        Map<String, Object> parsed = parseBody(body);
        if (parsed == null) return badRequest();
        String placement = body.containsKey("placement") ? text(body.get("placement")) : DEFAULT_PLACEMENT;
        if (placement == null || !PLACEMENTS.contains(placement)) return badPlacement();
        AdSlot slot = new AdSlot((String) parsed.get("name"), (String) parsed.get("size"),
            "news-slot-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8));
        slot.setPlacement(placement);
        slot.setEnabled(true);
        slot.setUpdatedAt(LocalDateTime.now());
        slotRepository.save(slot);
        slotPlatformSync.sync(slot);
        return ResponseEntity.ok(slot);
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@RequestHeader(value = "X-Token", required = false) String token,
                                    @PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        ProviderAuth.Result auth = providerAuth.authorize(token);
        if (auth.status() != ProviderAuth.Status.OK) return authError(auth);
        AdSlot slot = slotRepository.findById(id).orElse(null);
        if (slot == null) return ResponseEntity.status(404).body(Map.of("error", "广告位不存在"));
        Map<String, Object> parsed = parseBody(body);
        if (parsed == null) return badRequest();
        slot.setName((String) parsed.get("name"));
        slot.setSize((String) parsed.get("size"));
        if (body.containsKey("placement")) {
            String placement = text(body.get("placement"));
            if (placement == null || !PLACEMENTS.contains(placement)) return badPlacement();
            slot.setPlacement(placement);
        }
        if (body.containsKey("enabled")) {
            Object enabled = body.get("enabled");
            slot.setEnabled(enabled instanceof Boolean ? (Boolean) enabled : Boolean.parseBoolean(String.valueOf(enabled)));
        }
        slot.setUpdatedAt(LocalDateTime.now());
        slotRepository.save(slot);
        slotPlatformSync.sync(slot);
        return ResponseEntity.ok(slot);
    }

    private static Map<String, Object> parseBody(Map<String, Object> body) {
        if (body == null) return null;
        String name = text(body.get("name"));
        String size = text(body.get("size"));
        if (name == null || name.length() > 40 || size == null || size.length() > 20) return null;
        return Map.of("name", name, "size", size);
    }

    private static String text(Object value) {
        if (value == null) return null;
        String s = String.valueOf(value).trim();
        return s.isEmpty() ? null : s;
    }

    private static ResponseEntity<?> badRequest() {
        return ResponseEntity.badRequest().body(Map.of("error", "广告位名称（1–40 字）与尺寸（1–20 字）必填"));
    }

    private static ResponseEntity<?> badPlacement() {
        return ResponseEntity.badRequest().body(Map.of("error", "展示位置无效，可选：home-top（首页顶部横幅）/ home-right（首页右栏）"));
    }

    private static ResponseEntity<?> authError(ProviderAuth.Result auth) {
        int status = auth.status() == ProviderAuth.Status.FORBIDDEN ? 403 : 401;
        return ResponseEntity.status(status).body(Map.of("error", auth.error()));
    }
}
