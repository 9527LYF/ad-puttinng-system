package com.example.adplatform.service;

import com.example.adplatform.dto.AdResponse;
import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.AdRequestLog;
import com.example.adplatform.entity.UserInterest;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.AdRequestLogRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

@Service
public class AdServeService {
    private final AdRepository adRepository;
    private final InterestService interestService;
    private final AdRequestLogRepository requestLogRepository;

    public AdServeService(AdRepository adRepository, InterestService interestService, AdRequestLogRepository requestLogRepository) {
        this.adRepository = adRepository;
        this.interestService = interestService;
        this.requestLogRepository = requestLogRepository;
    }

    @Transactional
    public AdResponse serve(String uid, String slotId) {
        List<UserInterest> interests = interestService.topInterests(uid);
        Map<String, Double> weightByTag = new HashMap<>();
        for (UserInterest i : interests) weightByTag.put(i.getTag(), i.getWeight());

        List<Ad> candidates = adRepository.findByStatus("APPROVED");
        Ad best = null;
        double bestScore = 0;
        String bestTag = null;

        for (Ad ad : candidates) {
            if (ad.getBudget() == null || ad.getBudget() <= 0) continue;
            double score = score(ad, weightByTag);
            if (score > bestScore) {
                bestScore = score;
                best = ad;
                bestTag = topMatchedTag(ad, weightByTag);
            }
        }

        if (best == null) {
            // 无匹配广告时返回一条通用广告，保证媒体广告位不空白
            best = candidates.stream().filter(a -> a.getBudget() != null && a.getBudget() > 0).findFirst().orElse(null);
            if (best == null) return null;
            bestTag = "通用";
        }

        AdResponse response = new AdResponse(best.getId(), best.getTitle(), best.getCreativeUrl(), best.getBillingType(), "兴趣标签: " + bestTag);
        requestLogRepository.save(new AdRequestLog(uid, slotId, best.getId()));
        return response;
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
