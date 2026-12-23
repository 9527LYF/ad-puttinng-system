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

    @Test
    void fourthServeSkipsSeenAdAndAnotherUidIsUnaffected() {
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
            .containsExactly(first.getId(), first.getId(), first.getId());

        // 同一 uid 在 30 分钟内第 3 次之后过滤已经看过的广告，改投下一候选
        AdResponse r4 = adServeService.serve(uid, "news-banner-1");
        assertThat(r4.getAdId()).isEqualTo(second.getId());

        // 另一个 uid 的频次互不影响，仍从第一个候选开始
        AdResponse other = adServeService.serve(otherUid, "news-banner-1");
        assertThat(other.getAdId()).isEqualTo(first.getId());

        List<AdRequestLog> logs = requestLogRepository.findByUidAndCreatedAtAfter(uid, LocalDateTime.now().minusMinutes(30));
        assertThat(logs).hasSize(4);
        assertThat(logs.stream().filter(l -> l.getAdId().equals(first.getId())).count()).isEqualTo(3);
        assertThat(logs.stream().filter(l -> l.getAdId().equals(second.getId())).count()).isEqualTo(1);
    }
}
