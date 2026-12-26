package com.example.adplatform.service;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.UserInterest;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.UserInterestRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 真实兴趣标签目录：聚合 user_interest，过滤历史脏/测试标签，不暴露单个用户。
 * 供广告主创建广告下拉、新用户引导选项共用，保证两端标签一致。
 */
@Service
public class InterestTagCatalogService {
    private final UserInterestRepository userInterestRepository;
    private final AdRepository adRepository;

    public InterestTagCatalogService(UserInterestRepository userInterestRepository, AdRepository adRepository) {
        this.userInterestRepository = userInterestRepository;
        this.adRepository = adRepository;
    }

    public List<Map<String, Object>> tagOptions() {
        Map<String, Long> userCounts = new HashMap<>();
        Map<String, Double> weightByTag = new HashMap<>();
        for (Object[] row : userInterestRepository.findTagStats()) {
            if (row == null || row.length < 3 || row[0] == null || row[1] == null || row[2] == null) continue;
            String tag = String.valueOf(row[0]).trim();
            if (tag.isEmpty() || tag.length() > 20 || tag.indexOf('?') >= 0
                || tag.startsWith("stage2-") || tag.startsWith("zzz-")) continue;
            long users = ((Number) row[1]).longValue();
            double weight = ((Number) row[2]).doubleValue();
            if (users <= 0 || weight <= 0) continue;
            userCounts.merge(tag, users, Long::sum);
            weightByTag.merge(tag, weight, Double::sum);
        }
        // 冷启动兜底：可投广告的定向标签也应出现在目录里（否则全新库没有任何 user_interest 时
        // 广告主无法选标签、新用户引导也没有选项）；已有兴趣统计的标签保留原计数。
        for (Ad ad : AdScoreCalculator.candidatePool(adRepository.findByStatus("APPROVED"))) {
            String raw = ad.getTargetTags();
            if (raw == null) continue;
            for (String part : raw.split(",")) {
                String tag = part.trim();
                if (!validCatalogTag(tag)) continue;
                userCounts.putIfAbsent(tag, 0L);
                weightByTag.putIfAbsent(tag, 0.0);
            }
        }

        List<String> sortedTags = new ArrayList<>(userCounts.keySet());
        sortedTags.sort((a, b) -> {
            int byUsers = Long.compare(userCounts.get(b), userCounts.get(a));
            if (byUsers != 0) return byUsers;
            int byWeight = Double.compare(weightByTag.getOrDefault(b, 0.0), weightByTag.getOrDefault(a, 0.0));
            if (byWeight != 0) return byWeight;
            return a.compareTo(b);
        });
        List<Map<String, Object>> rows = new ArrayList<>();
        for (String tag : sortedTags) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("tag", tag);
            row.put("userCount", userCounts.get(tag).intValue());
            rows.add(row);
        }
        return rows;
    }

    private static boolean validCatalogTag(String tag) {
        return tag != null && !tag.isEmpty() && tag.length() <= 20 && tag.indexOf('?') < 0
            && !tag.startsWith("stage2-") && !tag.startsWith("zzz-");
    }

    /**
     * 新用户引导可选标签：只保留至少有一条健康可投广告（APPROVED、预算>0、素材正常）
     * 定向覆盖的真实标签。广告主标签目录仍返回全部真实标签，不受影响。
     */
    public List<Map<String, Object>> onboardingTagOptions() {
        Set<String> covered = new HashSet<>();
        for (Ad ad : AdScoreCalculator.candidatePool(adRepository.findByStatus("APPROVED"))) {
            String raw = ad.getTargetTags();
            if (raw == null) continue;
            for (String part : raw.split(",")) {
                String tag = part.trim();
                if (!tag.isEmpty()) covered.add(tag);
            }
        }
        return tagOptions().stream()
            .filter(row -> covered.contains(String.valueOf(row.get("tag"))))
            .toList();
    }
}
