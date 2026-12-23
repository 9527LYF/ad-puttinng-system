package com.example.adplatform.dto;

import com.example.adplatform.entity.Ad;

import java.util.List;
import java.util.Map;

/**
 * 一条广告在某个用户 / 上下文下的完整评分明细：
 * 同时保留原始分（后台展示）和归一化分（实际排序使用）。
 */
public class AdScoreBreakdown {
    private final Ad ad;
    private final double interestRaw;
    private final double interestNorm;
    private final int contextRaw;
    private final double contextNorm;
    private final double bidRaw;
    private final double bidNorm;
    private final double totalScore;
    private final boolean interestHit;
    private final boolean contextHit;
    private final List<Map<String, Object>> matchedInterests;
    private final List<String> matchedContextTags;
    private final String matchReason;

    public AdScoreBreakdown(Ad ad,
                            double interestRaw, double interestNorm,
                            int contextRaw, double contextNorm,
                            double bidRaw, double bidNorm,
                            double totalScore,
                            List<Map<String, Object>> matchedInterests,
                            List<String> matchedContextTags,
                            String matchReason) {
        this.ad = ad;
        this.interestRaw = interestRaw;
        this.interestNorm = interestNorm;
        this.interestHit = !matchedInterests.isEmpty();
        this.contextRaw = contextRaw;
        this.contextNorm = contextNorm;
        this.contextHit = contextRaw > 0;
        this.bidRaw = bidRaw;
        this.bidNorm = bidNorm;
        this.totalScore = totalScore;
        this.matchedInterests = List.copyOf(matchedInterests);
        this.matchedContextTags = List.copyOf(matchedContextTags);
        this.matchReason = matchReason;
    }

    public Ad getAd() { return ad; }
    public double getInterestRaw() { return interestRaw; }
    public double getInterestNorm() { return interestNorm; }
    public int getContextRaw() { return contextRaw; }
    public double getContextNorm() { return contextNorm; }
    public double getBidRaw() { return bidRaw; }
    public double getBidNorm() { return bidNorm; }
    public double getTotalScore() { return totalScore; }
    public boolean isInterestHit() { return interestHit; }
    public boolean isContextHit() { return contextHit; }
    public boolean isRelevant() { return interestHit || contextHit; }
    public List<Map<String, Object>> getMatchedInterests() { return matchedInterests; }
    public List<String> getMatchedContextTags() { return matchedContextTags; }
    public String getMatchReason() { return matchReason; }
}
