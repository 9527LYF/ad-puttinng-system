package com.example.adplatform;

import com.example.adplatform.dto.AdResponse;
import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.AdRequestLog;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.AdRequestLogRepository;
import com.example.adplatform.service.AdServeService;
import com.example.adplatform.service.InterestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("dev")
class AdServeConcurrencyTest {
    @Autowired AdServeService adServeService;
    @Autowired AdRepository adRepository;
    @Autowired AdRequestLogRepository requestLogRepository;
    @Autowired InterestService interestService;

    @Test
    void concurrentRequestsForSameUidStillRespectHourlyFrequency() throws Exception {
        String uid = "serve-lock-" + UUID.randomUUID();
        String tag = "lock-tag-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        interestService.setWeight(uid, tag, 10.0);
        Ad ad = new Ad();
        ad.setMemberId(1L);
        ad.setTitle("并发频控测试-" + UUID.randomUUID());
        ad.setCreativeUrl("/uploads/concurrency.png");
        ad.setBudget(1000.0);
        ad.setBillingType("CPC");
        ad.setBidPrice(2.0);
        ad.setTargetTags(tag);
        ad.setStatus("APPROVED");
        final Long adId = adRepository.saveAndFlush(ad).getId();

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<AdResponse>> futures = new ArrayList<>();
        try {
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return adServeService.serve(uid, "news-banner-1");
                }));
            }
            start.countDown();
            for (Future<AdResponse> future : futures) {
                assertThat(future.get(10, TimeUnit.SECONDS)).isNotNull();
            }
            List<AdRequestLog> logs = requestLogRepository.findByUid(uid);
            assertThat(logs).hasSize(threads);
            long normalForRelevant = logs.stream()
                .filter(log -> adId.equals(log.getAdId()) && !log.isFallback())
                .count();
            assertThat(normalForRelevant).isEqualTo(2L);
        } finally {
            pool.shutdownNow();
            requestLogRepository.deleteAll(requestLogRepository.findByUid(uid));
            adRepository.deleteById(adId);
        }
    }
}
