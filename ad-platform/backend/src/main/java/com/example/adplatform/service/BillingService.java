package com.example.adplatform.service;

import com.example.adplatform.entity.*;
import com.example.adplatform.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class BillingService {
    private final ImpressionRepository impressionRepository;
    private final ClickRepository clickRepository;
    private final SettlementRepository settlementRepository;
    private final AdRepository adRepository;
    private final MemberRepository memberRepository;

    public BillingService(ImpressionRepository impressionRepository, ClickRepository clickRepository,
                          SettlementRepository settlementRepository, AdRepository adRepository,
                          MemberRepository memberRepository) {
        this.impressionRepository = impressionRepository;
        this.clickRepository = clickRepository;
        this.settlementRepository = settlementRepository;
        this.adRepository = adRepository;
        this.memberRepository = memberRepository;
    }

    @Transactional
    public String recordImpression(Long adId, String uid, String slotId, String requestId, String mediaApiKey) {
        if (impressionRepository.existsByRequestId(requestId)) return "DUPLICATE";
        Ad ad = adRepository.findById(adId).orElse(null);
        if (ad == null) return "AD_NOT_FOUND";

        Impression imp = new Impression();
        imp.setAdId(adId);
        imp.setUid(uid);
        imp.setSlotId(slotId);
        imp.setRequestId(requestId);
        mediaMemberId(mediaApiKey).ifPresent(imp::setMediaMemberId);
        impressionRepository.save(imp);

        // CPM: 每累计 1000 次曝光结算一次
        if ("CPM".equalsIgnoreCase(ad.getBillingType())) {
            long count = impressionRepository.countByAdId(adId);
            if (count % 1000 == 0) {
                double cost = ad.getBidPrice() == null ? 0 : ad.getBidPrice();
                chargeAndSettle(ad, mediaApiKey, 1000, 0, cost, "CPM");
            }
        }
        return "OK";
    }

    @Transactional
    public String recordClick(Long adId, String uid, String slotId, String requestId, String mediaApiKey) {
        if (clickRepository.existsByRequestId(requestId)) return "DUPLICATE";
        Ad ad = adRepository.findById(adId).orElse(null);
        if (ad == null) return "AD_NOT_FOUND";

        Click click = new Click();
        click.setAdId(adId);
        click.setUid(uid);
        click.setSlotId(slotId);
        click.setRequestId(requestId);
        mediaMemberId(mediaApiKey).ifPresent(click::setMediaMemberId);
        clickRepository.save(click);

        // CPC: 每次有效点击扣费
        if ("CPC".equalsIgnoreCase(ad.getBillingType())) {
            double cost = ad.getBidPrice() == null ? 0 : ad.getBidPrice();
            chargeAndSettle(ad, mediaApiKey, 0, 1, cost, "CPC");
        }
        return "OK";
    }

    private void chargeAndSettle(Ad ad, String mediaApiKey, int impressions, int clicks, double cost, String billingType) {
        ad.setBudget(Math.max(0, (ad.getBudget() == null ? 0 : ad.getBudget()) - cost));
        adRepository.save(ad);

        Settlement s = new Settlement();
        s.setAdId(ad.getId());
        s.setBillingType(billingType);
        s.setImpressions(impressions);
        s.setClicks(clicks);
        s.setAmount(cost);
        Optional<Member> media = memberRepository.findByApiKey(mediaApiKey);
        if (media.isPresent()) {
            s.setMediaMemberId(media.get().getId());
            s.setMediaName(media.get().getName());
        }
        settlementRepository.save(s);
    }

    private Optional<Long> mediaMemberId(String mediaApiKey) {
        if (mediaApiKey == null || mediaApiKey.isBlank()) return Optional.empty();
        return memberRepository.findByApiKey(mediaApiKey).map(Member::getId);
    }
}
