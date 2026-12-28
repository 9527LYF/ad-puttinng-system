package com.example.adplatform.controller;

import com.example.adplatform.entity.Member;
import com.example.adplatform.dto.BrowseEventRequest;
import com.example.adplatform.repository.MemberRepository;
import com.example.adplatform.service.BrowseIngestService;
import com.example.adplatform.service.IdentityService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/events")
public class EventController {
    private final BrowseIngestService browseIngestService;
    private final IdentityService identityService;
    private final MemberRepository memberRepository;

    public EventController(BrowseIngestService browseIngestService, IdentityService identityService,
                           MemberRepository memberRepository) {
        this.browseIngestService = browseIngestService;
        this.identityService = identityService;
        this.memberRepository = memberRepository;
    }

    @PostMapping("/browse")
    public ResponseEntity<?> browse(@RequestBody BrowseEventRequest request,
                                    @RequestHeader(value = "X-Token", required = false) String headerToken,
                                    @RequestHeader(value = "X-Api-Key", required = false) String apiKey) {
        Member caller = apiKey == null ? null : memberRepository.findByApiKey(apiKey).orElse(null);
        if (caller == null || !"ECOMMERCE".equalsIgnoreCase(caller.getType())) {
            return ResponseEntity.status(403).body(Map.of("ok", false, "error", "仅电商会员可上报浏览事件"));
        }
        String candidateToken = headerToken != null && !headerToken.isBlank() ? headerToken
            : request.getToken();
        List<String> tags = new ArrayList<>();
        if (request.getTags() != null) tags.addAll(request.getTags());
        if (request.getCategory() != null && !request.getCategory().isBlank() && !tags.contains(request.getCategory())) {
            tags.add(request.getCategory());
        }
        String effectiveUid;
        String identifiedBy;
        if (candidateToken != null && !candidateToken.isBlank()) {
            String identity = identityService.resolveUid(candidateToken);
            if (identity == null) {
                return ResponseEntity.status(401).body(Map.of("ok", false, "error", "token 无效或已过期"));
            }
            effectiveUid = identity;
            identifiedBy = "token";
        } else {
            // 空 token：保留旧的 uid 演示路径；电商补报时只带已确认的 platformUid
            effectiveUid = request.getPlatformUid();
            if (effectiveUid == null || effectiveUid.isBlank() || effectiveUid.length() > 255) {
                return ResponseEntity.badRequest().body(Map.of("ok", false, "error", "platformUid 无效"));
            }
            identifiedBy = "manual";
        }
        boolean duplicate = browseIngestService.ingest(effectiveUid, tags, request.getRequestId());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("ok", true);
        out.put("uid", effectiveUid);
        out.put("tags", tags);
        out.put("identifiedBy", identifiedBy);
        if (duplicate) out.put("duplicate", true);
        return ResponseEntity.ok(out);
    }
}
