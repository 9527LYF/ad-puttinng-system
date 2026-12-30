package com.example.newsmedia.controller;

import com.example.newsmedia.config.ProviderAuth;
import com.example.newsmedia.config.PlacementCatalog;
import com.example.newsmedia.config.SlotPlatformSync;
import com.example.newsmedia.entity.AdSlot;
import com.example.newsmedia.repository.AdSlotRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 第四阶段 4A：新闻媒体主（provider，memberId=2）的广告位管理。
 * 写操作成功后同步登记到平台；不提供删除，用停用保留历史投放口径。
 */
@RestController
@RequestMapping("/api/provider/slots")
public class ProviderSlotController {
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
        String name = parseName(body);
        if (name == null) return badName();
        String placement = body != null && body.containsKey("placement")
            ? text(body.get("placement")) : PlacementCatalog.DEFAULT_PLACEMENT;
        if (!PlacementCatalog.contains(placement)) return badPlacement();
        // 规格是版位属性，不允许客户端任意指定；即使旧客户端传了 size 也忽略。
        AdSlot slot = new AdSlot(name, PlacementCatalog.specFor(placement),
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
        if (body == null) return badRequest();
        if (body.containsKey("name")) {
            String name = text(body.get("name"));
            if (name == null || name.length() > 40) return badName();
            slot.setName(name);
        }
        if (body.containsKey("placement")) {
            String placement = text(body.get("placement"));
            if (!PlacementCatalog.contains(placement)) return badPlacement();
            slot.setPlacement(placement);
        }
        String canonicalSize = PlacementCatalog.specFor(slot.getPlacement());
        if (canonicalSize != null) slot.setSize(canonicalSize);
        if (body.containsKey("enabled")) {
            Object enabled = body.get("enabled");
            slot.setEnabled(enabled instanceof Boolean ? (Boolean) enabled : Boolean.parseBoolean(String.valueOf(enabled)));
        }
        slot.setUpdatedAt(LocalDateTime.now());
        slotRepository.save(slot);
        slotPlatformSync.sync(slot);
        return ResponseEntity.ok(slot);
    }

    private static String parseName(Map<String, Object> body) {
        if (body == null) return null;
        String name = text(body.get("name"));
        return name == null || name.length() > 40 ? null : name;
    }

    private static String text(Object value) {
        if (value == null) return null;
        String s = String.valueOf(value).trim();
        return s.isEmpty() ? null : s;
    }

    private static ResponseEntity<?> badName() {
        return ResponseEntity.badRequest().body(Map.of("error", "广告位名称（1–40 字）必填"));
    }

    private static ResponseEntity<?> badRequest() {
        return ResponseEntity.badRequest().body(Map.of("error", "请求内容不能为空"));
    }

    private static ResponseEntity<?> badPlacement() {
        return ResponseEntity.badRequest().body(Map.of("error", "展示位置无效，可选：home-top（首页顶部横幅）/ home-right（首页右栏）"));
    }

    private static ResponseEntity<?> authError(ProviderAuth.Result auth) {
        int status = auth.status() == ProviderAuth.Status.FORBIDDEN ? 403 : 401;
        return ResponseEntity.status(status).body(Map.of("error", auth.error()));
    }
}
