package com.example.adplatform.service;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.AdRequestLog;
import com.example.adplatform.entity.Click;
import com.example.adplatform.entity.CpmProgress;
import com.example.adplatform.entity.Impression;
import com.example.adplatform.entity.Member;
import com.example.adplatform.entity.PlatformSlot;
import com.example.adplatform.entity.Settlement;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.AdRequestLogRepository;
import com.example.adplatform.repository.ClickRepository;
import com.example.adplatform.repository.CpmProgressRepository;
import com.example.adplatform.repository.ImpressionRepository;
import com.example.adplatform.repository.MemberRepository;
import com.example.adplatform.repository.PlatformSlotRepository;
import com.example.adplatform.repository.SettlementRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.Objects;

@Service
public class BillingService {
    private static final long CPM_IMPRESSION_UNIT = 1000L;

    private final ImpressionRepository impressionRepository;
    private final ClickRepository clickRepository;
    private final CpmProgressRepository cpmProgressRepository;
    private final SettlementRepository settlementRepository;
    private final AdRepository adRepository;
    private final MemberRepository memberRepository;
    private final PlatformSlotRepository platformSlotRepository;
    private final AdRequestLogRepository requestLogRepository;
    private final TransactionTemplate transactionTemplate;

    @Value("${billing.legacy-events-enabled:false}")
    private boolean legacyEventsEnabled;

    @Value("${billing.serve-ttl-minutes:30}")
    private long serveTtlMinutes;

    /**
     * 事务内数据库行锁 + request_id/serve_id 唯一约束保证幂等；
     * 多实例并发由数据库锁和唯一约束兜底。
     */
    public BillingService(ImpressionRepository impressionRepository, ClickRepository clickRepository,
                          CpmProgressRepository cpmProgressRepository,
                          SettlementRepository settlementRepository, AdRepository adRepository,
                          MemberRepository memberRepository, PlatformSlotRepository platformSlotRepository,
                          AdRequestLogRepository requestLogRepository,
                          PlatformTransactionManager transactionManager) {
        this.impressionRepository = impressionRepository;
        this.clickRepository = clickRepository;
        this.cpmProgressRepository = cpmProgressRepository;
        this.settlementRepository = settlementRepository;
        this.adRepository = adRepository;
        this.memberRepository = memberRepository;
        this.platformSlotRepository = platformSlotRepository;
        this.requestLogRepository = requestLogRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    public String recordImpression(Long adId, String uid, String slotId, String requestId, String mediaApiKey) {
        return record(true, adId, uid, slotId, requestId, mediaApiKey, null);
    }

    public String recordImpression(Long adId, String uid, String slotId, String requestId, String mediaApiKey, String serveId) {
        return record(true, adId, uid, slotId, requestId, mediaApiKey, serveId);
    }

    public String recordClick(Long adId, String uid, String slotId, String requestId, String mediaApiKey) {
        return record(false, adId, uid, slotId, requestId, mediaApiKey, null);
    }

    public String recordClick(Long adId, String uid, String slotId, String requestId, String mediaApiKey, String serveId) {
        return record(false, adId, uid, slotId, requestId, mediaApiKey, serveId);
    }

    private String record(boolean impression, Long adId, String uid, String slotId,
                          String requestId, String mediaApiKey, String serveId) {
        if (adId == null || slotId == null || slotId.isBlank()
                || requestId == null || requestId.isBlank()) {
            return "INVALID_REQUEST";
        }
        boolean strictServe = serveId != null && !serveId.isBlank();
        if (!strictServe && !legacyEventsEnabled) return "SERVE_ID_REQUIRED";
        try {
            String result = transactionTemplate.execute(status -> impression
                ? doRecordImpression(adId, uid, slotId, requestId, mediaApiKey, strictServe ? serveId : null)
                : doRecordClick(adId, uid, slotId, requestId, mediaApiKey, strictServe ? serveId : null));
            return result == null ? "INVALID_REQUEST" : result;
        } catch (DataIntegrityViolationException e) {
            boolean duplicated = impression
                ? impressionRepository.existsByRequestId(requestId)
                : clickRepository.existsByRequestId(requestId);
            return duplicated ? "DUPLICATE" : "CONFLICT";
        }
    }

    private String doRecordImpression(Long adId, String uid, String slotId, String requestId,
                                      String mediaApiKey, String serveId) {
        Member media = findMediaMember(mediaApiKey);
        if (media == null) return "INVALID_MEDIA";
        if (serveId != null) {
            String error = validateServe(adId, uid, slotId, serveId, media, true);
            if (error != null) return error;
        }
        if (impressionRepository.existsByRequestId(requestId)) return "DUPLICATE";
        if (serveId != null && impressionRepository.existsByServeId(serveId)) return "DUPLICATE";
        Ad ad = adRepository.findByIdForUpdate(adId).orElse(null);
        if (ad == null) return "AD_NOT_FOUND";
        if (!"APPROVED".equalsIgnoreCase(ad.getStatus())) return "AD_NOT_ACTIVE";
        if (budgetOf(ad) <= 0) return "BUDGET_EXHAUSTED";

        Impression imp = new Impression();
        imp.setAdId(adId);
        imp.setUid(uid);
        imp.setSlotId(slotId);
        imp.setRequestId(requestId);
        imp.setServeId(serveId);
        imp.setMediaMemberId(media.getId());
        impressionRepository.saveAndFlush(imp);

        // CPM: 每累计 1000 次曝光结算一次
        if ("CPM".equalsIgnoreCase(ad.getBillingType())) {
            CpmProgress progress = cpmProgressRepository
                .findByAdIdAndMediaMemberId(adId, media.getId()).orElse(null);
            long count;
            if (progress == null) {
                // 兼容升级前的历史曝光：首次只统计一次，之后按累计器 O(1) 递增。
                count = impressionRepository.countByAdIdAndMediaMemberId(adId, media.getId());
                progress = new CpmProgress(adId, media.getId(), count);
            } else {
                count = progress.getImpressionCount() + 1;
                progress.setImpressionCount(count);
            }
            cpmProgressRepository.save(progress);
            if (count > 0 && count % CPM_IMPRESSION_UNIT == 0) {
                chargeAndSettle(ad, media, (int) CPM_IMPRESSION_UNIT, 0, bidOf(ad), "CPM");
            }
        }
        return "OK";
    }

    private String doRecordClick(Long adId, String uid, String slotId, String requestId,
                                 String mediaApiKey, String serveId) {
        Member media = findMediaMember(mediaApiKey);
        if (media == null) return "INVALID_MEDIA";
        if (serveId != null) {
            String error = validateServe(adId, uid, slotId, serveId, media, false);
            if (error != null) return error;
        }
        if (clickRepository.existsByRequestId(requestId)) return "DUPLICATE";
        if (serveId != null && clickRepository.existsByServeId(serveId)) return "DUPLICATE";
        Ad ad = adRepository.findByIdForUpdate(adId).orElse(null);
        if (ad == null) return "AD_NOT_FOUND";
        if (!"APPROVED".equalsIgnoreCase(ad.getStatus())) return "AD_NOT_ACTIVE";
        if (budgetOf(ad) <= 0) return "BUDGET_EXHAUSTED";

        Click click = new Click();
        click.setAdId(adId);
        click.setUid(uid);
        click.setSlotId(slotId);
        click.setRequestId(requestId);
        click.setServeId(serveId);
        click.setMediaMemberId(media.getId());
        clickRepository.saveAndFlush(click);

        if ("CPC".equalsIgnoreCase(ad.getBillingType())) {
            chargeAndSettle(ad, media, 0, 1, bidOf(ad), "CPC");
        }
        return "OK";
    }

    private String validateServe(Long adId, String uid, String slotId, String serveId,
                                 Member media, boolean impression) {
        if (serveId.length() > 64) return "INVALID_SERVE";
        PlatformSlot slot = platformSlotRepository.findBySlotKey(slotId).orElse(null);
        if (slot == null) return "INVALID_SLOT";
        if (!Boolean.TRUE.equals(slot.getEnabled())) return "SLOT_UNAVAILABLE";
        if (!Objects.equals(media.getId(), slot.getMediaMemberId())) return "SLOT_FORBIDDEN";
        AdRequestLog log = requestLogRepository.findByServeId(serveId).orElse(null);
        if (log == null) return "INVALID_SERVE";
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(serveTtlMinutes > 0 ? serveTtlMinutes : 30);
        if (log.getCreatedAt() != null && log.getCreatedAt().isBefore(cutoff)) return "SERVE_EXPIRED";
        if (!Objects.equals(log.getAdId(), adId) || !Objects.equals(log.getSlotId(), slotId)) return "INVALID_SERVE";
        if (uid != null && !uid.isBlank() && log.getUid() != null && !log.getUid().equals(uid)) return "INVALID_SERVE";
        return null;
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
