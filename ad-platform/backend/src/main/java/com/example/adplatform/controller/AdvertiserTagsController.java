package com.example.adplatform.controller;

import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.entity.UserInterest;
import com.example.adplatform.repository.UserInterestRepository;
import com.example.adplatform.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 4B 验收反馈：创建广告的「定向标签」从手工输入改成真实兴趣标签下拉选项。
 * 只读聚合 user_interest，不暴露单个用户，不修改标签数据。
 */
@RestController
@RequestMapping("/api/advertiser")
@CrossOrigin(origins = "*")
public class AdvertiserTagsController {
    private final AuthService authService;
    private final UserInterestRepository userInterestRepository;

    public AdvertiserTagsController(AuthService authService, UserInterestRepository userInterestRepository) {
        this.authService = authService;
        this.userInterestRepository = userInterestRepository;
    }

    @GetMapping("/tags")
    public ResponseEntity<?> tags(@RequestHeader(value = "X-Token", required = false) String token) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER", "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要投放商权限"));

        Map<String, Set<String>> usersByTag = new HashMap<>();
        Map<String, Double> weightByTag = new HashMap<>();
        for (UserInterest interest : userInterestRepository.findAll()) {
            String raw = interest.getTag();
            if (raw == null || interest.getPlatformUid() == null) continue;
            String tag = raw.trim();
            if (tag.isEmpty() || tag.length() > 20 || tag.indexOf('?') >= 0
                    || tag.startsWith("stage2-") || tag.startsWith("zzz-")) continue;
            if (interest.getWeight() == null || interest.getWeight() <= 0) continue;
            usersByTag.computeIfAbsent(tag, k -> new HashSet<>()).add(interest.getPlatformUid());
            weightByTag.merge(tag, interest.getWeight(), Double::sum);
        }

        List<String> sortedTags = new ArrayList<>(usersByTag.keySet());
        sortedTags.sort((a, b) -> {
            int byUsers = Integer.compare(usersByTag.get(b).size(), usersByTag.get(a).size());
            if (byUsers != 0) return byUsers;
            int byWeight = Double.compare(weightByTag.getOrDefault(b, 0.0), weightByTag.getOrDefault(a, 0.0));
            if (byWeight != 0) return byWeight;
            return a.compareTo(b);
        });
        List<Map<String, Object>> rows = new ArrayList<>();
        for (String tag : sortedTags) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("tag", tag);
            row.put("userCount", usersByTag.get(tag).size());
            rows.add(row);
        }
        return ResponseEntity.ok(rows);
    }
}
