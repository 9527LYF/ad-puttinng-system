package com.example.adplatform.service;

import com.example.adplatform.dto.AdScoreBreakdown;
import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.UserInterest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 广告排序 v2 的唯一评分口径：
 *   score = 0.6 * 兴趣归一化分 + 0.2 * 上下文归一化分 + 0.2 * 出价归一化因子
 *
 * 原始分（兴趣命中权重和、上下文命中标签数、原始 bidPrice）仅用于后台展示；
 * 实际投放只使用归一化后的 0-1 因子。这里保持纯计算，不读写数据库。
 */
public final class AdScoreCalculator {
    public static final int MAX_CONTEXT_TAGS = 20;
    public static final double INTEREST_WEIGHT = 0.6;
    public static final double CONTEXT_WEIGHT = 0.2;
    public static final double BID_WEIGHT = 0.2;

    private AdScoreCalculator() {}

    /**
     * 可投候选池：APPROVED、素材/标题/定向标签正常、预算 > 0，按广告 ID 升序。
     * 任一定向标签带本地测试残留前缀 zzz-/stage2- 的整条广告都不入池。
     * 同页去重、频控由投放服务在候选池之外处理，不影响出价归一化的基线。
     */
    public static List<Ad> candidatePool(List<Ad> approvedAds) {
        if (approvedAds == null || approvedAds.isEmpty()) return List.of();
        return approvedAds.stream()
            .filter(ad -> ad != null && "APPROVED".equals(ad.getStatus()))
            .filter(ad -> ad.getTitle() != null && !ad.getTitle().isBlank() && ad.getTitle().indexOf('?') < 0)
            .filter(ad -> ad.getCreativeUrl() != null && !ad.getCreativeUrl().isBlank())
            .filter(ad -> ad.getTargetTags() != null && !ad.getTargetTags().isBlank() && ad.getTargetTags().indexOf('?') < 0)
            .filter(ad -> !hasLocalTestTag(ad.getTargetTags()))
            .filter(ad -> ad.getBudget() != null && ad.getBudget() > 0)
            .sorted(Comparator.comparing(Ad::getId, Comparator.nullsLast(Long::compareTo)))
            .toList();
    }

    private static boolean hasLocalTestTag(String raw) {
        for (String part : raw.split(",")) {
            String tag = part.trim();
            if (tag.startsWith("zzz-") || tag.startsWith("stage2-")) return true;
        }
        return false;
    }

    /** 解析上下文参数：逗号分隔，忽略空标签与含 ? 的脏标签，最多取前 20 个有效标签。 */
    public static Set<String> parseContextTags(String raw) {
        LinkedHashSet<String> tags = new LinkedHashSet<>();
        if (raw == null || raw.isBlank()) return tags;
        for (String part : raw.split(",")) {
            String tag = part.trim();
            if (tag.isEmpty() || tag.indexOf('?') >= 0) continue;
            tags.add(tag);
            if (tags.size() >= MAX_CONTEXT_TAGS) break;
        }
        return tags;
    }

    public static Map<String, Double> positiveInterestWeights(List<UserInterest> interests) {
        Map<String, Double> weightByTag = new LinkedHashMap<>();
        if (interests == null) return weightByTag;
        for (UserInterest interest : interests) {
            if (interest == null) continue;
            String raw = interest.getTag();
            if (raw == null) continue;
            String tag = raw.trim();
            if (tag.isEmpty() || tag.indexOf('?') >= 0) continue;
            Double weight = interest.getWeight();
            if (weight == null || weight <= 0) continue;
            weightByTag.merge(tag, weight, Double::sum);
        }
        return weightByTag;
    }

    /**
     * 给候选池里的每条广告计算分数；返回顺序与候选池一致。
     */
    public static List<AdScoreBreakdown> scoreAll(List<Ad> pool, List<UserInterest> interests,
                                                  Set<String> contextTags) {
        List<Ad> candidates = pool == null ? List.of() : pool;
        Map<String, Double> weightByTag = positiveInterestWeights(interests);
        double totalWeight = weightByTag.values().stream().mapToDouble(Double::doubleValue).sum();
        LinkedHashSet<String> contextTagSet = normalizeContextTags(contextTags);

        // 出价归一化基线取同计费类型候选池（排除同页/频控之前），保证同页连续请求稳定。
        Map<String, Double> maxBidByType = new HashMap<>();
        for (Ad ad : candidates) {
            String type = billingType(ad);
            Double bid = ad.getBidPrice();
            if (isKnownBillingType(type) && bid != null && bid > 0) {
                maxBidByType.merge(type, bid, Math::max);
            }
        }

        List<AdScoreBreakdown> rows = new ArrayList<>();
        for (Ad ad : candidates) {
            LinkedHashSet<String> adTags = parseTagSet(ad.getTargetTags(), Integer.MAX_VALUE);
            List<Map<String, Object>> matchedInterests = new ArrayList<>();
            double interestRaw = 0.0;
            String topInterestTag = null;
            double topWeight = -1.0;
            for (String tag : adTags) {
                Double weight = weightByTag.get(tag);
                if (weight == null || weight <= 0) continue;
                Map<String, Object> match = new LinkedHashMap<>();
                match.put("tag", tag);
                match.put("weight", weight);
                matchedInterests.add(match);
                interestRaw += weight;
                if (weight > topWeight) {
                    topWeight = weight;
                    topInterestTag = tag;
                }
            }

            List<String> matchedContextTags = new ArrayList<>();
            for (String tag : adTags) {
                if (contextTagSet.contains(tag)) matchedContextTags.add(tag);
            }
            int contextRaw = matchedContextTags.size();
            int unionSize = adTags.size() + contextTagSet.size() - contextRaw;

            double interestNorm = totalWeight > 0 ? clamp01(interestRaw / totalWeight) : 0.0;
            double contextNorm = unionSize > 0 ? clamp01((double) contextRaw / unionSize) : 0.0;

            String type = billingType(ad);
            double bidRaw = ad.getBidPrice() == null ? 0.0 : ad.getBidPrice();
            Double maxBid = maxBidByType.get(type);
            double bidNorm = (isKnownBillingType(type) && maxBid != null && maxBid > 0 && bidRaw > 0)
                ? clamp01(bidRaw / maxBid) : 0.0;

            double totalScore = roundScore(INTEREST_WEIGHT * interestNorm
                + CONTEXT_WEIGHT * contextNorm + BID_WEIGHT * bidNorm);

            String reason;
            if (!matchedInterests.isEmpty()) {
                reason = "兴趣标签: " + topInterestTag;
            } else if (!matchedContextTags.isEmpty()) {
                reason = "上下文匹配: " + matchedContextTags.get(0);
            } else {
                reason = "通用推荐";
            }

            rows.add(new AdScoreBreakdown(ad, interestRaw, interestNorm, contextRaw, contextNorm,
                bidRaw, bidNorm, totalScore, matchedInterests, matchedContextTags, reason));
        }
        return rows;
    }

    public static double roundScore(double score) {
        return Math.round(score * 1_000_000d) / 1_000_000d;
    }

    private static LinkedHashSet<String> normalizeContextTags(Set<String> tags) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (tags == null) return out;
        for (String raw : tags) {
            if (raw == null) continue;
            String tag = raw.trim();
            if (tag.isEmpty() || tag.indexOf('?') >= 0) continue;
            out.add(tag);
            if (out.size() >= MAX_CONTEXT_TAGS) break;
        }
        return out;
    }

    private static LinkedHashSet<String> parseTagSet(String raw, int limit) {
        LinkedHashSet<String> tags = new LinkedHashSet<>();
        if (raw == null || raw.isBlank()) return tags;
        for (String part : raw.split(",")) {
            String tag = part.trim();
            if (tag.isEmpty() || tag.indexOf('?') >= 0) continue;
            tags.add(tag);
            if (tags.size() >= limit) break;
        }
        return tags;
    }

    private static String billingType(Ad ad) {
        if (ad == null || ad.getBillingType() == null) return "";
        return ad.getBillingType().trim().toUpperCase(Locale.ROOT);
    }

    private static boolean isKnownBillingType(String type) {
        return "CPC".equals(type) || "CPM".equals(type);
    }

    private static double clamp01(double value) {
        return Math.max(0.0, Math.min(1.0, value));
    }
}
