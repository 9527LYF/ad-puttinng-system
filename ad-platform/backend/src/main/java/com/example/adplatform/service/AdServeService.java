package com.example.adplatform.service;

import com.example.adplatform.dto.AdResponse;
import com.example.adplatform.dto.AdScoreBreakdown;
import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.AdRequestLog;
import com.example.adplatform.entity.UserInterest;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.AdRequestLogRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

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
        return serve(uid, slotId, Set.of(), "");
    }

    @Transactional
    public AdResponse serve(String uid, String slotId, Set<Long> excludeAdIds) {
        return serve(uid, slotId, excludeAdIds, "");
    }

    /**
     * 排序 v2：0.6*兴趣归一化 + 0.2*上下文归一化 + 0.2*出价归一化。
     * 同页 excludeAdIds 和频控优先过滤；剩余候选有相关命中时按综合分选（同分轮播），
     * 没有相关命中时公平探索补位。若频控过滤后为空，则放宽频控并仅保留同页去重，
     * 只要还有未被本页排除的可投广告就绝不返回 null。
     */
    @Transactional
    public AdResponse serve(String uid, String slotId, Set<Long> excludeAdIds, String contextTags) {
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
        // 候选池健康过滤、按 id 升序；出价归一化基线取整池（排除/频控之前），同页多次请求分数稳定
        List<Ad> pool = AdScoreCalculator.candidatePool(adRepository.findByStatus("APPROVED"));
        Set<String> contextTagSet = AdScoreCalculator.parseContextTags(contextTags);
        List<AdScoreBreakdown> scored = AdScoreCalculator.scoreAll(pool, interests, contextTagSet);

        List<AdScoreBreakdown> eligible = new ArrayList<>();
        for (AdScoreBreakdown row : scored) {
            Ad ad = row.getAd();
            if (excluded.contains(ad.getId())) continue;
            if (freqBlocked(ad, recentAdCounts)) continue;
            eligible.add(row);
        }
        if (eligible.isEmpty()) {
            // 频控只是避免重复展示的优先级过滤：全部被频控时放宽频控，仍遵守本页去重。
            for (AdScoreBreakdown row : scored) {
                if (!excluded.contains(row.getAd().getId())) eligible.add(row);
            }
        }
        // 只有候选都被本页 excludeAdIds 排除时才允许空广告位。
        if (eligible.isEmpty()) return null;

        long servedCount = requestLogRepository.countByUid(uid);
        long rotationBase = (long) Objects.hashCode(uid) + servedCount;

        List<AdScoreBreakdown> relevant = eligible.stream()
            .filter(AdScoreBreakdown::isRelevant)
            .toList();
        AdScoreBreakdown chosen;
        if (!relevant.isEmpty()) {
            // 有命中：仅命中候选按加权总分竞争；同分档内按 uid+历史投放数确定性轮播
            double bestScore = relevant.stream()
                .mapToDouble(AdScoreBreakdown::getTotalScore)
                .max().orElse(0.0);
            List<AdScoreBreakdown> tied = relevant.stream()
                .filter(row -> Double.compare(row.getTotalScore(), bestScore) == 0)
                .sorted(Comparator.comparing((AdScoreBreakdown row) -> row.getAd().getId(),
                    Comparator.nullsLast(Long::compareTo)))
                .toList();
            int start = (int) Math.floorMod(rotationBase, (long) tied.size());
            chosen = tied.get(start);
        } else {
            // 兴趣、上下文都没有命中：忽略综合分/出价，按全部可投候选公平轮播（探索）
            List<AdScoreBreakdown> explore = eligible.stream()
                .sorted(Comparator.comparing((AdScoreBreakdown row) -> row.getAd().getId(),
                    Comparator.nullsLast(Long::compareTo)))
                .toList();
            int start = (int) Math.floorMod(rotationBase, (long) explore.size());
            chosen = explore.get(start);
        }

        Ad best = chosen.getAd();
        String serveId = UUID.randomUUID().toString();
        requestLogRepository.save(new AdRequestLog(uid, slotId, best.getId(), serveId));
        return new AdResponse(best.getId(), best.getTitle(), best.getCreativeUrl(),
            best.getBillingType(), chosen.getMatchReason(), serveId);
    }

    private boolean freqBlocked(Ad ad, Map<Long, Long> recentAdCounts) {
        return freqMaxPerUserAd > 0 && freqWindowMinutes > 0
            && recentAdCounts.getOrDefault(ad.getId(), 0L) >= freqMaxPerUserAd;
    }
}
