package com.example.adplatform;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.Settlement;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.ClickRepository;
import com.example.adplatform.repository.SettlementRepository;
import com.example.adplatform.service.AuthService;
import com.example.adplatform.service.BillingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("dev")
class BudgetConcurrencyTest {
    private static final String NEWS_KEY = "newsmedia-key";
    @Autowired AdRepository adRepository;
    @Autowired ClickRepository clickRepository;
    @Autowired SettlementRepository settlementRepository;
    @Autowired BillingService billingService;
    @Autowired AuthService authService;
    @Autowired com.example.adplatform.controller.AdvertiserController advertiserController;

    @BeforeEach
    void clean() {
        clickRepository.deleteAll();
        settlementRepository.deleteAll();
        adRepository.deleteAll();
    }

    private Ad createAd(double budget, double bid) {
        Ad ad = new Ad();
        ad.setMemberId(1L);
        ad.setTitle("并发预算-" + UUID.randomUUID());
        ad.setCreativeUrl("/uploads/budget-test.png");
        ad.setBudget(budget);
        ad.setBillingType("CPC");
        ad.setBidPrice(bid);
        ad.setTargetTags("数码");
        ad.setStatus("APPROVED");
        return adRepository.save(ad);
    }

    @Test
    void concurrentTopupDoesNotLoseUpdates() throws Exception {
        Ad ad = createAd(0.0, 1.0);
        String token = authService.login("advertiser", "123456").getToken();
        int threads = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<ResponseEntity<?>>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return advertiserController.topup(token, ad.getId(), Map.of("amount", 1));
                }));
            }
            start.countDown();
            for (Future<ResponseEntity<?>> f : futures) f.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        assertThat(adRepository.findById(ad.getId()).orElseThrow().getBudget()).isEqualTo(10.0);
    }

    @Test
    void concurrentClicksNeverOverdrawBudget() throws Exception {
        Ad ad = createAd(10.0, 3.0);
        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                final int idx = i;
                futures.add(pool.submit(() -> {
                    start.await();
                    return billingService.recordClick(ad.getId(), "U1", "news-banner-1", "budget-c-" + idx, NEWS_KEY);
                }));
            }
            start.countDown();
            for (Future<String> f : futures) f.get(20, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        Ad after = adRepository.findById(ad.getId()).orElseThrow();
        List<Settlement> settlements = settlementRepository.findAll();
        double sum = settlements.stream().mapToDouble(Settlement::getAmount).sum();
        assertThat(after.getBudget()).isGreaterThanOrEqualTo(0.0);
        assertThat(sum).isLessThanOrEqualTo(10.0);
        assertThat(sum + after.getBudget()).isEqualTo(10.0);
    }
}
