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
     * 正常路径先做同页去重和频控，再按相关优先/公平探索选择；
     * 全部被频控时从同页可用候选中选择最久未下发的广告，不再看相关性与综合分。
     * 兜底日志不计入频控；只有候选全部被本页 excludeAdIds 排除时才返回 null。
     */
    @Transactional
    public AdResponse serve(String uid, String slotId, Set<Long> excludeAdIds, String contextTags) {
        Set<Long> excluded = excludeAdIds == null ? Set.of() : excludeAdIds;

        Map<Long, Long> recentAdCounts = new HashMap<>();
        Map<Long, LocalDateTime> lastServedAt = new HashMap<>();
        LocalDateTime since = LocalDateTime.now().minusMinutes(freqWindowMinutes);
        for (AdRequestLog log : requestLogRepository.findByUid(uid)) {
            if (log.getAdId() == null) continue;
            LocalDateTime createdAt = log.getCreatedAt();
            // 频控只统计窗口内的正常下发；兜底记录不会继续抬高计数造成自锁。
            if (!log.isFallback() && createdAt != null && createdAt.isAfter(since)) {
                recentAdCounts.merge(log.getAdId(), 1L, Long::sum);
            }
            // 最久未下发判断使用全部历史（含兜底），保证兜底自身也持续轮换。
            if (createdAt != null) {
                lastServedAt.merge(log.getAdId(), createdAt,
                    (a, b) -> a.isAfter(b) ? a : b);
            }
        }

        List<UserInterest> interests = interestService.topInterests(uid);
        // 候选池健康过滤、按 id 升序；出价归一化基线取整池（排除/频控之前），同页多次请求分数稳定
        List<Ad> pool = AdScoreCalculator.candidatePool(adRepository.findByStatus("APPROVED"));
        Set<String> contextTagSet = AdScoreCalculator.parseContextTags(contextTags);
        List<AdScoreBreakdown> scored = AdScoreCalculator.scoreAll(pool, interests, contextTagSet);

        List<AdScoreBreakdown> eligible0 = scored.stream()
            .filter(row -> !excluded.contains(row.getAd().getId()))
            .toList();
        // 只有候选都被本页 excludeAdIds 排除时才允许空广告位。
        if (eligible0.isEmpty()) return null;
        List<AdScoreBreakdown> eligible = eligible0.stream()
            .filter(row -> !freqBlocked(row.getAd(), recentAdCounts))
            .toList();

        long servedCount = requestLogRepository.countByUidAndSlotId(uid, slotId);
        long rotationBase = (long) Objects.hashCode(uid + "|" + slotId) + servedCount;
        boolean fallback = eligible.isEmpty();
        AdScoreBreakdown chosen;
        if (fallback) {
            // 兜底只看最后下发时间：从未下发优先，其次最久未下发，同时间按广告 id 升序。
            Comparator<AdScoreBreakdown> oldestFirst = Comparator
                .comparing((AdScoreBreakdown row) -> lastServedAt.get(row.getAd().getId()),
                    Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(row -> row.getAd().getId(), Comparator.nullsLast(Long::compareTo));
            chosen = eligible0.stream().min(oldestFirst).orElseThrow();
        } else {
            List<AdScoreBreakdown> relevant = eligible.stream()
                .filter(AdScoreBreakdown::isRelevant)
                .toList();
            if (!relevant.isEmpty()) {
                // 有命中：仅命中候选按加权总分竞争；同分档按 uid+slotId 独立投放数轮播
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
        }

        Ad best = chosen.getAd();
        String serveId = UUID.randomUUID().toString();
        requestLogRepository.save(new AdRequestLog(uid, slotId, best.getId(), serveId, fallback));
        return new AdResponse(best.getId(), best.getTitle(), best.getCreativeUrl(),
            best.getBillingType(), chosen.getMatchReason(), serveId);
    }

    private boolean freqBlocked(Ad ad, Map<Long, Long> recentAdCounts) {
        return freqMaxPerUserAd > 0 && freqWindowMinutes > 0
            && recentAdCounts.getOrDefault(ad.getId(), 0L) >= freqMaxPerUserAd;
    }
}
