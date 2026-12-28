package com.example.adplatform;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.Impression;
import com.example.adplatform.entity.Settlement;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.ClickRepository;
import com.example.adplatform.repository.CpmProgressRepository;
import com.example.adplatform.repository.ImpressionRepository;
import com.example.adplatform.repository.SettlementRepository;
import com.example.adplatform.service.BillingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class BillingServiceTest {
    private static final String NEWS_KEY = "newsmedia-key";
    private static final String FEED_KEY = "feedmedia-key";
    private static final String ECOMMERCE_KEY = "ecommerce-key";

    @Autowired BillingService billingService;
    @Autowired AdRepository adRepository;
    @Autowired ImpressionRepository impressionRepository;
    @Autowired ClickRepository clickRepository;
    @Autowired CpmProgressRepository cpmProgressRepository;
    @Autowired SettlementRepository settlementRepository;

    @BeforeEach
    void clean() {
        impressionRepository.deleteAll();
        clickRepository.deleteAll();
        settlementRepository.deleteAll();
        cpmProgressRepository.deleteAll();
        adRepository.deleteAll();
    }

    private Ad createAd(String title, String billingType, double budget, double bidPrice, String status) {
        Ad ad = new Ad();
        ad.setTitle(title);
        ad.setBillingType(billingType);
        ad.setBudget(budget);
        ad.setBidPrice(bidPrice);
        ad.setStatus(status);
        ad.setMemberId(1L);
        ad.setCreativeUrl("data:image/svg+xml;charset=utf-8,x");
        ad.setTargetTags("数码");
        return adRepository.save(ad);
    }

    @Test
    void invalidInputsAreRejectedWithoutSideEffects() {
        Ad pending = createAd("pending", "CPC", 10, 2, "PENDING");
        Ad rejected = createAd("rejected", "CPC", 10, 2, "REJECTED");
        Ad approved = createAd("approved", "CPC", 10, 2, "APPROVED");

        // 缺失/未知/非 MEDIA 类型的媒体 Key
        assertThat(billingService.recordClick(approved.getId(), "U1", "s1", "r1", null)).isEqualTo("INVALID_MEDIA");
        assertThat(billingService.recordClick(approved.getId(), "U1", "s1", "r1", " ")).isEqualTo("INVALID_MEDIA");
        assertThat(billingService.recordClick(approved.getId(), "U1", "s1", "r1", "unknown-key")).isEqualTo("INVALID_MEDIA");
        assertThat(billingService.recordClick(approved.getId(), "U1", "s1", "r1", ECOMMERCE_KEY)).isEqualTo("INVALID_MEDIA");

        // 必填项缺失、未知广告、非 APPROVED 广告
        assertThat(billingService.recordImpression(approved.getId(), "U1", "s1", " ", NEWS_KEY)).isEqualTo("INVALID_REQUEST");
        assertThat(billingService.recordImpression(approved.getId(), "U1", " ", "r2", NEWS_KEY)).isEqualTo("INVALID_REQUEST");
        assertThat(billingService.recordClick(null, "U1", "s1", "r3", NEWS_KEY)).isEqualTo("INVALID_REQUEST");
        assertThat(billingService.recordImpression(999999L, "U1", "s1", "r4", NEWS_KEY)).isEqualTo("AD_NOT_FOUND");
        assertThat(billingService.recordImpression(pending.getId(), "U1", "s1", "r5", NEWS_KEY)).isEqualTo("AD_NOT_ACTIVE");
        assertThat(billingService.recordClick(rejected.getId(), "U1", "s1", "r6", NEWS_KEY)).isEqualTo("AD_NOT_ACTIVE");

        assertThat(impressionRepository.count()).isZero();
        assertThat(clickRepository.count()).isZero();
        assertThat(settlementRepository.count()).isZero();
        assertThat(adRepository.findById(approved.getId()).orElseThrow().getBudget()).isEqualTo(10.0);
    }

    @Test
    void duplicateClickIsIdempotentAndCpcChargesOnce() {
        Ad ad = createAd("cpc dup", "CPC", 10, 3, "APPROVED");
        assertThat(billingService.recordClick(ad.getId(), "U1", "news-banner-1", "dup-1", NEWS_KEY)).isEqualTo("OK");
        assertThat(billingService.recordClick(ad.getId(), "U1", "news-banner-1", "dup-1", NEWS_KEY)).isEqualTo("DUPLICATE");

        assertThat(clickRepository.count()).isEqualTo(1);
        assertThat(settlementRepository.count()).isEqualTo(1);
        Settlement s = settlementRepository.findAll().get(0);
        assertThat(s.getAmount()).isEqualTo(3.0);
        assertThat(s.getBillingType()).isEqualTo("CPC");
        assertThat(s.getClicks()).isEqualTo(1);
        assertThat(s.getImpressions()).isZero();
        assertThat(s.getMediaMemberId()).isEqualTo(2L);
        assertThat(s.getMediaName()).isEqualTo("新闻头条");
        assertThat(adRepository.findById(ad.getId()).orElseThrow().getBudget()).isEqualTo(7.0);
    }

    @Test
    void impressionIsIdempotentAndDoesNotChargeCpc() {
        Ad ad = createAd("cpc imp", "CPC", 10, 3, "APPROVED");
        assertThat(billingService.recordImpression(ad.getId(), "U1", "feed-card-1", "imp-1", FEED_KEY)).isEqualTo("OK");
        assertThat(billingService.recordImpression(ad.getId(), "U1", "feed-card-1", "imp-1", FEED_KEY)).isEqualTo("DUPLICATE");

        assertThat(impressionRepository.count()).isEqualTo(1);
        assertThat(settlementRepository.count()).isZero();
        assertThat(adRepository.findById(ad.getId()).orElseThrow().getBudget()).isEqualTo(10.0);
        assertThat(impressionRepository.findAll().get(0).getMediaMemberId()).isEqualTo(3L);
    }

    @Test
    void budgetIsTruncatedAndNeverNegative() {
        Ad ad = createAd("truncate", "CPC", 10, 3, "APPROVED");
        for (int i = 1; i <= 4; i++) {
            assertThat(billingService.recordClick(ad.getId(), "U1", "news-banner-1", "t" + i, NEWS_KEY)).isEqualTo("OK");
        }
        List<Settlement> settlements = settlementRepository.findAll();
        assertThat(settlements).extracting(Settlement::getAmount).containsExactlyInAnyOrder(3.0, 3.0, 3.0, 1.0);
        assertThat(settlements.stream().mapToDouble(Settlement::getAmount).sum()).isEqualTo(10.0);
        assertThat(adRepository.findById(ad.getId()).orElseThrow().getBudget()).isEqualTo(0.0);

        assertThat(billingService.recordClick(ad.getId(), "U1", "news-banner-1", "t5", NEWS_KEY)).isEqualTo("BUDGET_EXHAUSTED");
        assertThat(clickRepository.count()).isEqualTo(4);
        assertThat(settlementRepository.count()).isEqualTo(4);

        // 预算正好用完
        Ad exact = createAd("exact", "CPC", 6, 3, "APPROVED");
        assertThat(billingService.recordClick(exact.getId(), "U1", "news-banner-1", "e1", NEWS_KEY)).isEqualTo("OK");
        assertThat(billingService.recordClick(exact.getId(), "U1", "news-banner-1", "e2", NEWS_KEY)).isEqualTo("OK");
        assertThat(adRepository.findById(exact.getId()).orElseThrow().getBudget()).isEqualTo(0.0);
        assertThat(billingService.recordClick(exact.getId(), "U1", "news-banner-1", "e3", NEWS_KEY)).isEqualTo("BUDGET_EXHAUSTED");
        assertThat(settlementRepository.findAll().stream()
            .filter(s -> exact.getId().equals(s.getAdId())).count()).isEqualTo(2);
    }

    @Test
    void concurrentDuplicateClickRecordsOnlyOnce() throws Exception {
        Ad ad = createAd("concurrent", "CPC", 10, 3, "APPROVED");
        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(threads);
        List<Future<String>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    try {
                        return billingService.recordClick(ad.getId(), "U1", "news-banner-1", "concurrent-1", NEWS_KEY);
                    } finally {
                        done.countDown();
                    }
                }));
            }
            start.countDown();
            assertThat(done.await(15, TimeUnit.SECONDS)).isTrue();
            List<String> results = new ArrayList<>();
            for (Future<String> f : futures) results.add(f.get(5, TimeUnit.SECONDS));
            assertThat(results.stream().filter("OK"::equals).count()).isEqualTo(1);
            assertThat(results.stream().filter("DUPLICATE"::equals).count()).isEqualTo(threads - 1);
        } finally {
            pool.shutdownNow();
        }
        assertThat(clickRepository.count()).isEqualTo(1);
        assertThat(settlementRepository.count()).isEqualTo(1);
        assertThat(settlementRepository.findAll().get(0).getAmount()).isEqualTo(3.0);
        assertThat(adRepository.findById(ad.getId()).orElseThrow().getBudget()).isEqualTo(7.0);
    }

    @Test
    void cpmChargesOnEveryThousandImpressionsAndCapsAtRemainingBudget() {
        Ad ad = createAd("cpm", "CPM", 7, 10, "APPROVED");
        for (int i = 1; i <= 999; i++) {
            assertThat(billingService.recordImpression(ad.getId(), "U1", "feed-card-1", "cpm-" + i, FEED_KEY)).isEqualTo("OK");
        }
        assertThat(adRepository.findById(ad.getId()).orElseThrow().getBudget()).isEqualTo(7.0);
        assertThat(settlementRepository.count()).isZero();

        assertThat(billingService.recordImpression(ad.getId(), "U1", "feed-card-1", "cpm-1000", FEED_KEY)).isEqualTo("OK");
        assertThat(settlementRepository.count()).isEqualTo(1);
        Settlement s = settlementRepository.findAll().get(0);
        assertThat(s.getBillingType()).isEqualTo("CPM");
        assertThat(s.getImpressions()).isEqualTo(1000);
        assertThat(s.getClicks()).isZero();
        assertThat(s.getAmount()).isEqualTo(7.0);
        assertThat(s.getMediaMemberId()).isEqualTo(3L);
        assertThat(adRepository.findById(ad.getId()).orElseThrow().getBudget()).isEqualTo(0.0);

        assertThat(billingService.recordImpression(ad.getId(), "U1", "feed-card-1", "cpm-1001", FEED_KEY)).isEqualTo("BUDGET_EXHAUSTED");
        assertThat(impressionRepository.count()).isEqualTo(1000);
    }

    @Test
    void cpmSettlesPerMediaInsteadOfGlobalCount() {
        Ad ad = createAd("cpm-cross-media", "CPM", 1000, 10, "APPROVED");
        for (int i = 1; i <= 999; i++) {
            assertThat(billingService.recordImpression(ad.getId(), "U1", "news-banner-1", "cn-" + i, NEWS_KEY)).isEqualTo("OK");
            assertThat(billingService.recordImpression(ad.getId(), "U1", "feed-card-1", "cf-" + i, FEED_KEY)).isEqualTo("OK");
        }
        assertThat(settlementRepository.count()).isZero();
        assertThat(billingService.recordImpression(ad.getId(), "U1", "news-banner-1", "cn-1000", NEWS_KEY)).isEqualTo("OK");
        List<Settlement> afterNews = settlementRepository.findAll();
        assertThat(afterNews).hasSize(1);
        assertThat(afterNews.get(0).getMediaMemberId()).isEqualTo(2L);
        assertThat(afterNews.get(0).getAmount()).isEqualTo(10.0);

        assertThat(billingService.recordImpression(ad.getId(), "U1", "feed-card-1", "cf-1000", FEED_KEY)).isEqualTo("OK");
        List<Settlement> all = settlementRepository.findAll();
        assertThat(all).hasSize(2);
        assertThat(all).extracting(Settlement::getMediaMemberId).containsExactlyInAnyOrder(2L, 3L);
    }

    @Test
    void legacyImpressionsInitializeCpmProgressBeforeIncrementalCounting() {
        Ad ad = createAd("cpm legacy", "CPM", 100, 10, "APPROVED");
        for (int i = 1; i <= 999; i++) {
            Impression imp = new Impression();
            imp.setAdId(ad.getId());
            imp.setUid("legacy-user");
            imp.setSlotId("feed-card-1");
            imp.setMediaMemberId(3L);
            imp.setRequestId("legacy-" + i);
            impressionRepository.saveAndFlush(imp);
        }
        assertThat(cpmProgressRepository.count()).isZero();

        assertThat(billingService.recordImpression(ad.getId(), "U1", "feed-card-1",
            "legacy-next", FEED_KEY)).isEqualTo("OK");
        assertThat(cpmProgressRepository.findByAdIdAndMediaMemberId(ad.getId(), 3L)
            .orElseThrow().getImpressionCount()).isEqualTo(1000L);
        assertThat(settlementRepository.count()).isEqualTo(1);
        assertThat(settlementRepository.findAll().get(0).getAmount()).isEqualTo(10.0);
    }
}
