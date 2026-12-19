package com.example.adplatform.service;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.Click;
import com.example.adplatform.entity.Impression;
import com.example.adplatform.entity.Member;
import com.example.adplatform.entity.Settlement;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.ClickRepository;
import com.example.adplatform.repository.ImpressionRepository;
import com.example.adplatform.repository.MemberRepository;
import com.example.adplatform.repository.SettlementRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class BillingService {
    private static final long CPM_IMPRESSION_UNIT = 1000L;

    private final ImpressionRepository impressionRepository;
    private final ClickRepository clickRepository;
    private final SettlementRepository settlementRepository;
    private final AdRepository adRepository;
    private final MemberRepository memberRepository;
    private final TransactionTemplate transactionTemplate;

    /**
     * 单实例内串行化计费写入：拿锁 -> 开启事务 -> 查重/写事件/扣费/结算 -> 提交 -> 释放锁。
     * 数据库 impression/click 的 request_id 唯一约束作为多实例/异常情况下的兜底。
     */
    private final Object billingLock = new Object();

    public BillingService(ImpressionRepository impressionRepository, ClickRepository clickRepository,
                          SettlementRepository settlementRepository, AdRepository adRepository,
                          MemberRepository memberRepository, PlatformTransactionManager transactionManager) {
        this.impressionRepository = impressionRepository;
        this.clickRepository = clickRepository;
        this.settlementRepository = settlementRepository;
        this.adRepository = adRepository;
        this.memberRepository = memberRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public String recordImpression(Long adId, String uid, String slotId, String requestId, String mediaApiKey) {
        return record(true, adId, uid, slotId, requestId, mediaApiKey);
    }

    public String recordClick(Long adId, String uid, String slotId, String requestId, String mediaApiKey) {
        return record(false, adId, uid, slotId, requestId, mediaApiKey);
    }

    private String record(boolean impression, Long adId, String uid, String slotId,
                          String requestId, String mediaApiKey) {
        if (adId == null || slotId == null || slotId.isBlank()
                || requestId == null || requestId.isBlank()) {
            return "INVALID_REQUEST";
        }
        synchronized (billingLock) {
            try {
                String result = transactionTemplate.execute(status -> impression
                    ? doRecordImpression(adId, uid, slotId, requestId, mediaApiKey)
                    : doRecordClick(adId, uid, slotId, requestId, mediaApiKey));
                return result == null ? "INVALID_REQUEST" : result;
            } catch (DataIntegrityViolationException e) {
                // request_id 唯一约束兜底：并发重复只保留第一条事件与第一笔结算
                return "DUPLICATE";
            }
        }
    }

    private String doRecordImpression(Long adId, String uid, String slotId, String requestId, String mediaApiKey) {
        Member media = findMediaMember(mediaApiKey);
        if (media == null) return "INVALID_MEDIA";
        if (impressionRepository.existsByRequestId(requestId)) return "DUPLICATE";
        Ad ad = adRepository.findById(adId).orElse(null);
        if (ad == null) return "AD_NOT_FOUND";
        if (!"APPROVED".equalsIgnoreCase(ad.getStatus())) return "AD_NOT_ACTIVE";
        if (budgetOf(ad) <= 0) return "BUDGET_EXHAUSTED";

        Impression imp = new Impression();
        imp.setAdId(adId);
        imp.setUid(uid);
        imp.setSlotId(slotId);
        imp.setRequestId(requestId);
        imp.setMediaMemberId(media.getId());
        impressionRepository.saveAndFlush(imp);

        // CPM: 每累计 1000 次曝光结算一次
        if ("CPM".equalsIgnoreCase(ad.getBillingType())) {
            long count = impressionRepository.countByAdId(adId);
            if (count > 0 && count % CPM_IMPRESSION_UNIT == 0) {
                chargeAndSettle(ad, media, (int) CPM_IMPRESSION_UNIT, 0, bidOf(ad), "CPM");
            }
        }
        return "OK";
    }

    private String doRecordClick(Long adId, String uid, String slotId, String requestId, String mediaApiKey) {
        Member media = findMediaMember(mediaApiKey);
        if (media == null) return "INVALID_MEDIA";
        if (clickRepository.existsByRequestId(requestId)) return "DUPLICATE";
        Ad ad = adRepository.findById(adId).orElse(null);
        if (ad == null) return "AD_NOT_FOUND";
        if (!"APPROVED".equalsIgnoreCase(ad.getStatus())) return "AD_NOT_ACTIVE";
        if (budgetOf(ad) <= 0) return "BUDGET_EXHAUSTED";

        Click click = new Click();
        click.setAdId(adId);
        click.setUid(uid);
        click.setSlotId(slotId);
        click.setRequestId(requestId);
        click.setMediaMemberId(media.getId());
        clickRepository.saveAndFlush(click);

        // CPC: 每次有效点击扣费（预算不足时只扣剩余预算）
        if ("CPC".equalsIgnoreCase(ad.getBillingType())) {
            chargeAndSettle(ad, media, 0, 1, bidOf(ad), "CPC");
        }
        return "OK";
    }

    private void chargeAndSettle(Ad ad, Member media, int impressions, int clicks, double requestedCost,
                                 String billingType) {
        double budget = budgetOf(ad);
        double actual = Math.min(Math.max(0, requestedCost), budget);
        if (actual <= 0) return;
        ad.setBudget(Math.max(0, budget - actual));
        adRepository.save(ad);

        Settlement s = new Settlement();
        s.setAdId(ad.getId());
        s.setBillingType(billingType);
        s.setImpressions(impressions);
        s.setClicks(clicks);
        s.setAmount(actual);
        s.setMediaMemberId(media.getId());
        s.setMediaName(media.getName());
        settlementRepository.save(s);
    }

    private Member findMediaMember(String mediaApiKey) {
        if (mediaApiKey == null || mediaApiKey.isBlank()) return null;
        Member member = memberRepository.findByApiKey(mediaApiKey).orElse(null);
        if (member == null || !"MEDIA".equalsIgnoreCase(member.getType())) return null;
        return member;
    }

    private double budgetOf(Ad ad) {
        return ad.getBudget() == null ? 0 : ad.getBudget();
    }

    private double bidOf(Ad ad) {
        return ad.getBidPrice() == null ? 0 : ad.getBidPrice();
    }
}
