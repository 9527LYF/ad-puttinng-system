package com.example.adplatform;

import com.example.adplatform.dto.AdResponse;
import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.PlatformSlot;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.ImpressionRepository;
import com.example.adplatform.repository.PlatformSlotRepository;
import com.example.adplatform.service.AdServeService;
import com.example.adplatform.service.BillingService;
import com.example.adplatform.service.InterestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "billing.legacy-events-enabled=false")
@ActiveProfiles("dev")
@Transactional
class StrictEventValidationTest {
    private static final String NEWS_KEY = "newsmedia-key";
    private static final String FEED_KEY = "feedmedia-key";

    @Autowired AdServeService adServeService;
    @Autowired AdRepository adRepository;
    @Autowired PlatformSlotRepository slotRepository;
    @Autowired ImpressionRepository impressionRepository;
    @Autowired BillingService billingService;
    @Autowired InterestService interestService;

    @Test
    void serveIdSlotOwnershipAndLegacySwitchAreEnforced() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String tag = "strict-tag-" + suffix;
        String uid = "strict-uid-" + suffix;
        String slotKey = "strict-slot-" + suffix;
        interestService.setWeight(uid, tag, 100.0);

        PlatformSlot slot = new PlatformSlot(slotKey, 2L, "严格校验广告位", "300x250", true);
        slot.setPlacement("home-top");
        slotRepository.save(slot);

        Ad ad = new Ad();
        ad.setMemberId(1L);
        ad.setTitle("严格校验广告-" + suffix);
        ad.setCreativeUrl("/uploads/strict.png");
        ad.setBudget(100.0);
        ad.setBillingType("CPC");
        ad.setBidPrice(2.0);
        ad.setTargetTags(tag);
        ad.setStatus("APPROVED");
        ad = adRepository.save(ad);

        AdResponse served = adServeService.serve(uid, slotKey);
        assertThat(served).isNotNull();
        assertThat(served.getAdId()).isEqualTo(ad.getId());
        assertThat(served.getServeId()).isNotBlank();

        // 无 serveId：严格模式拒绝
        assertThat(billingService.recordClick(ad.getId(), uid, slotKey, "req-" + suffix, NEWS_KEY))
            .isEqualTo("SERVE_ID_REQUIRED");
        // 非所属媒体：拒绝
        assertThat(billingService.recordClick(ad.getId(), uid, slotKey, "req2-" + suffix, FEED_KEY, served.getServeId()))
            .isEqualTo("SLOT_FORBIDDEN");
        // 合法点击只记一次
        assertThat(billingService.recordClick(ad.getId(), uid, slotKey, "req3-" + suffix, NEWS_KEY, served.getServeId()))
            .isEqualTo("OK");
        assertThat(billingService.recordClick(ad.getId(), uid, slotKey, "req4-" + suffix, NEWS_KEY, served.getServeId()))
            .isEqualTo("DUPLICATE");
        assertThat(impressionRepository.countByAdId(ad.getId())).isZero();
    }
}
