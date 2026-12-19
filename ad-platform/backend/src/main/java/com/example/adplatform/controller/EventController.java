package com.example.adplatform.controller;

import com.example.adplatform.dto.BrowseEventRequest;
import com.example.adplatform.service.IdentityService;
import com.example.adplatform.service.InterestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/events")
@CrossOrigin(origins = "*")
public class EventController {
    private final InterestService interestService;
    private final IdentityService identityService;

    public EventController(InterestService interestService, IdentityService identityService) {
        this.interestService = interestService;
        this.identityService = identityService;
    }

    @PostMapping("/browse")
    public ResponseEntity<?> browse(@RequestBody BrowseEventRequest request,
                                    @RequestParam(defaultValue = "") String token) {
        List<String> tags = new ArrayList<>();
        if (request.getTags() != null) tags.addAll(request.getTags());
        if (request.getCategory() != null && !request.getCategory().isBlank() && !tags.contains(request.getCategory())) {
            tags.add(request.getCategory());
        }
        if (token != null && !token.isBlank()) {
            String identity = identityService.resolveUid(token);
            if (identity == null) {
                return ResponseEntity.status(401).body(Map.of("ok", false, "error", "token 无效或已过期"));
            }
            interestService.addTags(identity, tags);
            return ResponseEntity.ok(Map.of("ok", true, "uid", identity, "tags", tags, "identifiedBy", "token"));
        }
        // 空 token：保留旧的 uid 演示路径
        String effectiveUid = request.getPlatformUid();
        interestService.addTags(effectiveUid, tags);
        return ResponseEntity.ok(Map.of("ok", true, "uid", effectiveUid, "tags", tags, "identifiedBy", "manual"));
    }
}
