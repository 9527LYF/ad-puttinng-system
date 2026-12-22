package com.example.adplatform.service;

import com.example.adplatform.dto.AdResponse;
import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.AdRequestLog;
import com.example.adplatform.entity.UserInterest;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.AdRequestLogRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AdServeService {
    private final AdRepository adRepository;
    private final InterestService interestService;
    private final AdRequestLogRepository requestLogRepository;

    @Value("${ad.serve.freq-window-minutes:30}")
    private long freqWindowMinutes;

    @Value("${ad.serve.freq-max-per-user-ad:3}")
    private int freqMaxPerUserAd;

    public AdServeService(AdRepository adRepository, InterestService interestService, AdRequestLogRepository requestLogRepository) {
        this.adRepository = adRepository;
        this.interestService = interestService;
        this.requestLogRepository = requestLogRepository;
    }

    @Transactional
    public AdResponse serve(String uid, String slotId) {
        return serve(uid, slotId, Set.of());
    }

    /**
     * 同页多个广告位时，前端按顺序调用 serve，并把已分配（即将展示）的 adId 通过 excludeAdIds 传入，
     * 这里在候选排序中跳过这些广告，保证一个页面里不会多个版位重复展示同一张广告；
     * 候选不足时宁可不展示（返回 null），不再为了填充而重复同一广告。
     */
    @Transactional
    public AdResponse serve(String uid, String slotId, Set<Long> excludeAdIds) {
        Set<Long> excluded = excludeAdIds == null ? Set.of() : excludeAdIds;
        // 4B 频控：统计窗口内同一 uid 已看到每个广告的次数（AdRequestLog 为每次 serve 记录）
        Map<Long, Long> recentAdCounts = new HashMap<>();
        if (freqMaxPerUserAd > 0 && freqWindowMinutes > 0) {
            LocalDateTime since = LocalDateTime.now().minusMinutes(freqWindowMinutes);
            for (AdRequestLog log : requestLogRepository.findByUidAndCreatedAtAfter(uid, since)) {
                if (log.getAdId() != null) recentAdCounts.merge(log.getAdId(), 1L, Long::sum);
            }
        }
        List<UserInterest> interests = interestService.topInterests(uid);
        Map<String, Double> weightByTag = new HashMap<>();
        for (UserInterest i : interests) {
            String tag = i.getTag();
            // 历史测试遗留的乱码兴趣标签（如 "????"）不参与匹配，避免把乱码测试广告推到正式版位
            if (tag == null || tag.isBlank() || tag.indexOf('?') >= 0) continue;
            weightByTag.put(tag, i.getWeight());
        }

        List<Ad> candidates = adRepository.findByStatus("APPROVED").stream()
            // 基本素材校验 + 固定按 id 排序，避免无排序的兜底选中历史乱码测试广告
            .filter(ad -> ad.getTitle() != null && !ad.getTitle().isBlank() && ad.getTitle().indexOf('?') < 0)
            .filter(ad -> ad.getCreativeUrl() != null && !ad.getCreativeUrl().isBlank())
            .filter(ad -> ad.getTargetTags() != null && !ad.getTargetTags().isBlank() && ad.getTargetTags().indexOf('?') < 0)
            .sorted(Comparator.comparing(Ad::getId))
            .toList();
        Ad best = null;
        double bestScore = 0;
        String bestTag = null;

        for (Ad ad : candidates) {
            if (ad.getBudget() == null || ad.getBudget() <= 0) continue;
            if (excluded.contains(ad.getId())) continue;
            if (freqBlocked(ad, recentAdCounts)) continue;
            double score = score(ad, weightByTag);
            if (score > bestScore) {
                bestScore = score;
                best = ad;
                bestTag = topMatchedTag(ad, weightByTag);
            }
        }

        if (best == null) {
            // 无匹配广告或匹配广告均已在本页展示过时，取一条未展示的通用广告；没有则不展示
            best = candidates.stream()
                .filter(a -> a.getBudget() != null && a.getBudget() > 0)
                .filter(a -> !excluded.contains(a.getId()))
                .filter(a -> !freqBlocked(a, recentAdCounts))
                .findFirst().orElse(null);
            if (best == null) return null;
            bestTag = "通用";
        }

        AdResponse response = new AdResponse(best.getId(), best.getTitle(), best.getCreativeUrl(), best.getBillingType(), "兴趣标签: " + bestTag);
        requestLogRepository.save(new AdRequestLog(uid, slotId, best.getId()));
        return response;
    }

    private boolean freqBlocked(Ad ad, Map<Long, Long> recentAdCounts) {
        return freqMaxPerUserAd > 0 && freqWindowMinutes > 0
            && recentAdCounts.getOrDefault(ad.getId(), 0L) >= freqMaxPerUserAd;
    }

    private double score(Ad ad, Map<String, Double> weightByTag) {
        if (ad.getTargetTags() == null || ad.getTargetTags().isBlank()) return 0;
        double score = 0;
        for (String tag : ad.getTargetTags().split(",")) {
            Double w = weightByTag.get(tag.trim());
            if (w != null) score += w;
        }
        return score;
    }

    private String topMatchedTag(Ad ad, Map<String, Double> weightByTag) {
        if (ad.getTargetTags() == null) return "通用";
        return Arrays.stream(ad.getTargetTags().split(","))
            .map(String::trim)
            .filter(weightByTag::containsKey)
            .max(Comparator.comparingDouble(weightByTag::get))
            .orElse("通用");
    }
}
