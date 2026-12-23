package com.example.adplatform.service;

import com.example.adplatform.entity.InterestAudit;
import com.example.adplatform.entity.UserInterest;
import com.example.adplatform.repository.InterestAuditRepository;
import com.example.adplatform.repository.UserInterestRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

@Service
public class InterestService {
    private final UserInterestRepository repository;
    private final InterestAuditRepository auditRepository;

    public InterestService(UserInterestRepository repository, InterestAuditRepository auditRepository) {
        this.repository = repository;
        this.auditRepository = auditRepository;
    }

    @Transactional
    public void addTags(String platformUid, List<String> tags) {
        for (String tag : tags) {
            if (tag == null || tag.isBlank()) continue;
            UserInterest interest = repository.findByPlatformUidAndTag(platformUid, tag).orElse(null);
            if (interest == null) {
                interest = new UserInterest(platformUid, tag, 1.0);
                interest.setSource("AUTO");
            } else {
                interest.setWeight(interest.getWeight() + 1.0);
                // 行为自动累加不覆盖人工校准来源：保持原有 MANUAL 标记
            }
            interest.setUpdatedAt(java.time.LocalDateTime.now());
            repository.save(interest);
        }
    }

    public List<UserInterest> topInterests(String platformUid) {
        return repository.findByPlatformUidOrderByWeightDesc(platformUid);
    }

    public List<UserInterest> allInterests(String platformUid) {
        // 兴趣档案按权重从大到小展示；权重相同按 id 稳定排序
        return repository.findAllByPlatformUid(platformUid).stream()
            .sorted(Comparator.comparingDouble((UserInterest i) -> i.getWeight() == null ? 0.0 : i.getWeight())
                .reversed()
                .thenComparing(UserInterest::getId, Comparator.nullsLast(Long::compareTo)))
            .toList();
    }

    /** 管理员人工校准：保留原签名，额外标记 MANUAL 并写审计 */
    @Transactional
    public void setWeight(String platformUid, String tag, Double weight) {
        setWeight(platformUid, tag, weight, "admin", null);
    }

    /** 管理员人工校准（带操作者与理由），供审计使用 */
    @Transactional
    public void setWeight(String platformUid, String tag, Double weight, String operator, String reason) {
        UserInterest interest = repository.findByPlatformUidAndTag(platformUid, tag).orElse(null);
        String action;
        Double oldWeight;
        if (interest == null) {
            interest = new UserInterest(platformUid, tag, weight);
            oldWeight = 0.0;
            action = "ADD";
        } else {
            oldWeight = interest.getWeight();
            interest.setWeight(weight);
            action = "UPDATE";
        }
        interest.setSource("MANUAL");
        interest.setUpdatedAt(java.time.LocalDateTime.now());
        repository.save(interest);
        auditRepository.save(new InterestAudit(platformUid, tag, oldWeight, weight, action, operator, reason));
    }

    public List<InterestAudit> audits(String platformUid) {
        return auditRepository.findByPlatformUidOrderByCreatedAtDesc(platformUid);
    }

    /**
     * 新用户引导：仅允许没有任何 user_interest 记录的账号初始化兴趣，避免覆盖人工校准/浏览权重。
     * 每个选中标签权重 1.0（与一次浏览信号同量级），写入现有审计机制。
     */
    @Transactional
    public boolean onboard(String platformUid, List<String> tags) {
        if (tags == null || tags.isEmpty()) return false;
        if (platformUid == null || platformUid.isBlank()) return false;
        if (!repository.findAllByPlatformUid(platformUid).isEmpty()) return false;
        for (String tag : tags) {
            setWeight(platformUid, tag, 1.0, "onboarding", "新用户引导标签");
        }
        return true;
    }
}
