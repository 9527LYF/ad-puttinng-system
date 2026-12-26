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
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("dev")
@Transactional
class AdServeFrequencyTest {
    @Autowired AdServeService adServeService;
    @Autowired AdRepository adRepository;
    @Autowired AdRequestLogRepository requestLogRepository;
    @Autowired InterestService interestService;

    private Ad createAd(String title, String tag, double bidPrice) {
        Ad ad = new Ad();
        ad.setTitle(title);
        ad.setCreativeUrl("/uploads/freq-test.png");
        ad.setBudget(100.0);
        ad.setBillingType("CPC");
        ad.setBidPrice(bidPrice);
        ad.setTargetTags(tag);
        ad.setStatus("APPROVED");
        ad.setMemberId(1L);
        return adRepository.save(ad);
    }

    private AdRequestLog log(String uid, Ad ad, boolean fallback, LocalDateTime createdAt) {
        AdRequestLog log = new AdRequestLog(uid, "freq-setup", ad.getId(), UUID.randomUUID().toString(), fallback);
        log.setCreatedAt(createdAt);
        return requestLogRepository.save(log);
    }

    @Test
    void thirdServeWithinHourSkipsSeenAdAndAnotherUidIsUnaffected() {
        String uid = "freq-" + UUID.randomUUID();
        String otherUid = "freq-other-" + UUID.randomUUID();
        String tag = "tag" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        interestService.setWeight(uid, tag, 10.0);
        interestService.setWeight(otherUid, tag, 10.0);
        // 用不同出价保持 A/B 分数有确定高低，专注验证频控而非同分轮播
        Ad first = createAd("频率测试广告A-" + UUID.randomUUID(), tag, 2.0);
        Ad second = createAd("频率测试广告B-" + UUID.randomUUID(), tag, 1.0);

        AdResponse r1 = adServeService.serve(uid, "news-banner-1");
        AdResponse r2 = adServeService.serve(uid, "news-banner-1");
        AdResponse r3 = adServeService.serve(uid, "news-banner-1");
        assertThat(List.of(r1.getAdId(), r2.getAdId(), r3.getAdId()))
            .containsExactly(first.getId(), first.getId(), second.getId());

        // 另一个 uid 的频次互不影响，仍从第一个候选开始
        AdResponse other = adServeService.serve(otherUid, "news-banner-1");
        assertThat(other.getAdId()).isEqualTo(first.getId());

        List<AdRequestLog> logs = requestLogRepository.findByUidAndCreatedAtAfter(uid, LocalDateTime.now().minusHours(1));
        assertThat(logs).hasSize(3);
        assertThat(logs.stream().filter(l -> l.getAdId().equals(first.getId())).count()).isEqualTo(2);
        assertThat(logs.stream().filter(l -> l.getAdId().equals(second.getId())).count()).isEqualTo(1);
    }

    @Test
    void dailyLimitSpansHoursAndFallbackLogsDoNotConsumeEitherQuota() {
        String dailyUid = "freq-day-" + UUID.randomUUID();
        String dailyTag = "day" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        interestService.setWeight(dailyUid, dailyTag, 10.0);
        Ad dailyFirst = createAd("日频广告A-" + UUID.randomUUID(), dailyTag, 2.0);
        Ad dailySecond = createAd("日频广告B-" + UUID.randomUUID(), dailyTag, 1.0);
        for (int i = 0; i < 5; i++) {
            log(dailyUid, dailyFirst, false, LocalDateTime.now().minusHours(2).minusMinutes(i));
        }

        // 5 条均已跨出 1 小时，小时额度已释放，但 24 小时第 6 次仍被过滤。
        AdResponse daily = adServeService.serve(dailyUid, "news-banner-1");
        assertThat(daily.getAdId()).isEqualTo(dailySecond.getId());

        String fallbackUid = "freq-fallback-quota-" + UUID.randomUUID();
        String fallbackTag = "fallback" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        interestService.setWeight(fallbackUid, fallbackTag, 10.0);
        Ad fallbackFirst = createAd("兜底额度广告A-" + UUID.randomUUID(), fallbackTag, 2.0);
        createAd("兜底额度广告B-" + UUID.randomUUID(), fallbackTag, 1.0);
        log(fallbackUid, fallbackFirst, false, LocalDateTime.now().minusMinutes(5));
        for (int i = 0; i < 10; i++) {
            log(fallbackUid, fallbackFirst, true, LocalDateTime.now().minusMinutes(4));
        }

        // 正常日志只有 1 条；10 条兜底日志不占 2/小时或 5/天额度。
        AdResponse afterFallbackLogs = adServeService.serve(fallbackUid, "news-banner-1");
        assertThat(afterFallbackLogs.getAdId()).isEqualTo(fallbackFirst.getId());
        assertThat(requestLogRepository.findByServeId(afterFallbackLogs.getServeId()).orElseThrow().isFallback()).isFalse();
        assertThat(requestLogRepository.findByUid(fallbackUid).stream()
            .filter(l -> !l.isFallback() && fallbackFirst.getId().equals(l.getAdId())).count()).isEqualTo(2);
    }
}
