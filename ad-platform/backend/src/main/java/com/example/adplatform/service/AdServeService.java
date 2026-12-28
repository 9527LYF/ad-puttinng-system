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
    private final ServeLockService serveLockService;

    @Value("${ad.serve.freq-max-per-hour:2}")
    private int freqMaxPerHour;

    @Value("${ad.serve.freq-max-per-day:5}")
    private int freqMaxPerDay;

    public AdServeService(AdRepository adRepository, InterestService interestService,
                          AdRequestLogRepository requestLogRepository, ServeLockService serveLockService) {
        this.adRepository = adRepository;
        this.interestService = interestService;
        this.requestLogRepository = requestLogRepository;
        this.serveLockService = serveLockService;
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
        if (uid == null || uid.isBlank() || uid.length() > 255) {
            throw new IllegalArgumentException("uid 无效");
        }
        // 同一用户的并发分发串行执行，确保频控计数和轮播步进不会因竞态被绕过。
        serveLockService.acquire(uid);

        LocalDateTime now = LocalDateTime.now();
        LocalDateTime hourSince = now.minusHours(1);
        LocalDateTime daySince = now.minusHours(24);
        Map<Long, Long> hourlyAdCounts = toCountMap(
            requestLogRepository.countNormalByUidSince(uid, hourSince));
        Map<Long, Long> dailyAdCounts = toCountMap(
            requestLogRepository.countNormalByUidSince(uid, daySince));
        Map<Long, LocalDateTime> lastServedAt = new HashMap<>();
        for (Object[] row : requestLogRepository.findLastServedAtByUid(uid)) {
            if (row == null || row.length < 2 || row[0] == null || row[1] == null) continue;
            lastServedAt.put(((Number) row[0]).longValue(), (LocalDateTime) row[1]);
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
            .filter(row -> !freqBlocked(row.getAd(), hourlyAdCounts, dailyAdCounts))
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
                // 在完整候选环上步进并跳过频控项，避免 eligible 缩短后取模造成部分广告饥饿。
                List<AdScoreBreakdown> explore = eligible0.stream()
                    .sorted(Comparator.comparing((AdScoreBreakdown row) -> row.getAd().getId(),
                        Comparator.nullsLast(Long::compareTo)))
                    .toList();
                int start = (int) Math.floorMod(rotationBase, (long) explore.size());
                chosen = explore.get(start);
                for (int offset = 0; offset < explore.size(); offset++) {
                    AdScoreBreakdown candidate = explore.get((start + offset) % explore.size());
                    if (!freqBlocked(candidate.getAd(), hourlyAdCounts, dailyAdCounts)) {
                        chosen = candidate;
                        break;
                    }
                }
            }
        }

        Ad best = chosen.getAd();
        String serveId = UUID.randomUUID().toString();
        requestLogRepository.save(new AdRequestLog(uid, slotId, best.getId(), serveId, fallback));
        return new AdResponse(best.getId(), best.getTitle(), best.getCreativeUrl(),
            best.getBillingType(), chosen.getMatchReason(), serveId);
    }

    private boolean freqBlocked(Ad ad, Map<Long, Long> hourlyAdCounts, Map<Long, Long> dailyAdCounts) {
        boolean hourBlocked = freqMaxPerHour > 0
            && hourlyAdCounts.getOrDefault(ad.getId(), 0L) >= freqMaxPerHour;
        boolean dayBlocked = freqMaxPerDay > 0
            && dailyAdCounts.getOrDefault(ad.getId(), 0L) >= freqMaxPerDay;
        return hourBlocked || dayBlocked;
    }

    private static Map<Long, Long> toCountMap(java.util.List<Object[]> rows) {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : rows) {
            if (row == null || row.length < 2 || row[0] == null || row[1] == null) continue;
            counts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return counts;
    }
}
