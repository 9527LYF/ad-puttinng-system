package com.example.adplatform.controller;

import com.example.adplatform.entity.PlatformSlot;
import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.repository.PlatformSlotRepository;
import com.example.adplatform.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/** 管理员只读查看全部已登记广告位（媒体主在各媒体站管理自身广告位） */
@RestController
@RequestMapping("/api/admin/slots")
@CrossOrigin(origins = "*")
public class AdminSlotController {
    private final PlatformSlotRepository platformSlotRepository;
    private final AuthService authService;

    public AdminSlotController(PlatformSlotRepository platformSlotRepository, AuthService authService) {
        this.platformSlotRepository = platformSlotRepository;
        this.authService = authService;
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestHeader(value = "X-Token", required = false) String token) {
        PlatformUser user = authService.requireRole(token, "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要管理员权限"));
        List<PlatformSlot> list = platformSlotRepository.findAll().stream()
            .sorted(Comparator.comparing(PlatformSlot::getMediaMemberId, Comparator.nullsLast(Long::compareTo))
                .thenComparing(PlatformSlot::getId))
            .toList();
        return ResponseEntity.ok(list);
    }
}
