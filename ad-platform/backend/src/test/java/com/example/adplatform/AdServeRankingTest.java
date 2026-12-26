package com.example.adplatform;

import com.example.adplatform.dto.AdResponse;
import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.AdRequestLog;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.AdRequestLogRepository;
import com.example.adplatform.service.AdScoreCalculator;
import com.example.adplatform.service.AdServeService;
import com.example.adplatform.service.InterestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("dev")
@Transactional
class AdServeRankingTest {
    @Autowired AdServeService adServeService;
    @Autowired AdRepository adRepository;
    @Autowired AdRequestLogRepository requestLogRepository;
    @Autowired InterestService interestService;

    private Ad createAd(String title, String targetTags, String billingType, double bidPrice) {
        Ad ad = new Ad();
        ad.setMemberId(1L);
        ad.setTitle(title);
        ad.setCreativeUrl("/uploads/ranking-test.png");
        ad.setBudget(1000.0);
        ad.setBillingType(billingType);
        ad.setBidPrice(bidPrice);
        ad.setTargetTags(targetTags);
        ad.setStatus("APPROVED");
        return adRepository.save(ad);
    }

    private static String suffix() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }

    @Test
    void noHitExploresByRotationInsteadOfPickingHighBid() {
        String highBidTag = "explore-unused-" + suffix();
        Ad highBid = createAd("探索高出价-" + suffix(), highBidTag, "CPM", 1_000_000.0);
        List<Ad> pool = AdScoreCalculator.candidatePool(adRepository.findByStatus("APPROVED"));
        int highIndex = pool.indexOf(highBid);
        assertThat(highIndex).isGreaterThanOrEqualTo(0);

        String uid = null;
        for (int i = 0; i < 5000; i++) {
            String candidate = "rank-explore-" + UUID.randomUUID();
            int start = (int) Math.floorMod((long) Objects.hashCode(candidate), (long) pool.size());
            if (start != highIndex) {
                uid = candidate;
                break;
            }
        }
        assertThat(uid).isNotNull();
        String noMatchContext = "no-such-context-" + suffix();

        int start1 = (int) Math.floorMod((long) Objects.hashCode(uid), (long) pool.size());
        AdResponse r1 = adServeService.serve(uid, "news-banner-1", Set.of(), noMatchContext);
        assertThat(r1.getAdId()).isEqualTo(pool.get(start1).getId());
        assertThat(r1.getAdId()).isNotEqualTo(highBid.getId());
        assertThat(r1.getMatchReason()).isEqualTo("通用推荐");

        int start2 = (int) Math.floorMod((long) Objects.hashCode(uid) + 1L, (long) pool.size());
        AdResponse r2 = adServeService.serve(uid, "news-banner-1", Set.of(), noMatchContext);
        assertThat(r2.getAdId()).isEqualTo(pool.get(start2).getId());
        assertThat(r2.getAdId()).isNotEqualTo(r1.getAdId());

        // 同页 excludeAdIds 在剩余候选上继续按偏移轮播
        Long excludedId = r1.getAdId();
        List<Ad> remaining = pool.stream().filter(a -> !a.getId().equals(excludedId)).toList();
        int start3 = (int) Math.floorMod((long) Objects.hashCode(uid) + 2L, (long) remaining.size());
        AdResponse r3 = adServeService.serve(uid, "news-banner-1", Set.of(excludedId), noMatchContext);
        assertThat(r3.getAdId()).isEqualTo(remaining.get(start3).getId());
        assertThat(r3.getAdId()).isNotEqualTo(excludedId);
    }

    @Test
    void excludedOrFrequencyBlockedCandidatesFallBackToExplorationAndRelaxedFrequency() {
        String uid = "rank-single-interest-" + UUID.randomUUID();
        String interestTag = "rank-single-interest-tag-" + suffix();
        interestService.setWeight(uid, interestTag, 1.0);
        Ad onlyRelevant = createAd("唯一相关广告-" + suffix(), interestTag, "CPM", 1.0);
        createAd("无关探索广告-" + suffix(), "rank-single-unrelated-" + suffix(), "CPM", 1_000_000.0);

        for (int i = 0; i < 3; i++) {
            AdResponse top = adServeService.serve(uid, "news-banner-1");
            assertThat(top.getAdId()).isEqualTo(onlyRelevant.getId());

            AdResponse sidebar = adServeService.serve(uid, "news-sidebar-1", Set.of(top.getAdId()));
            assertThat(sidebar).isNotNull();
            assertThat(sidebar.getAdId()).isNotEqualTo(onlyRelevant.getId());
            assertThat(sidebar.getMatchReason()).isEqualTo("通用推荐");
        }

        // 唯一相关广告达到频控后，顶部回落探索而不是变空。
        AdResponse fourth = adServeService.serve(uid, "news-banner-1");
        assertThat(fourth).isNotNull();
        assertThat(fourth.getAdId()).isNotEqualTo(onlyRelevant.getId());
        assertThat(fourth.getMatchReason()).isEqualTo("通用推荐");

        // 把整池都补到频控上限，验证放宽频控后仍按相关优先/探索规则补位。
        List<Ad> pool = AdScoreCalculator.candidatePool(adRepository.findByStatus("APPROVED"));
        List<AdRequestLog> recent = requestLogRepository.findByUidAndCreatedAtAfter(
            uid, java.time.LocalDateTime.now().minusMinutes(30));
        for (Ad ad : pool) {
            long count = recent.stream().filter(log -> ad.getId().equals(log.getAdId())).count();
            for (long i = count; i < 3; i++) {
                requestLogRepository.save(new AdRequestLog(uid, "freq-setup", ad.getId(), UUID.randomUUID().toString()));
            }
        }
        long beforeFallback = requestLogRepository.countByUid(uid);

        AdResponse fallbackTop = adServeService.serve(uid, "news-banner-1");
        assertThat(fallbackTop).isNotNull();
        assertThat(fallbackTop.getAdId()).isEqualTo(onlyRelevant.getId());

        AdResponse fallbackSidebar = adServeService.serve(
            uid, "news-sidebar-1", Set.of(fallbackTop.getAdId()));
        assertThat(fallbackSidebar).isNotNull();
        assertThat(fallbackSidebar.getAdId()).isNotEqualTo(onlyRelevant.getId());
        assertThat(requestLogRepository.countByUid(uid)).isEqualTo(beforeFallback + 2);
    }

    @Test
    void relevantLowBidEligibleBeatsIrrelevantHighBid() {
        String uid = "rank-interest-" + UUID.randomUUID();
        String interestTag = "rank-interest-tag-" + suffix();
        String fillerTag = "rank-filler-" + suffix();
        String unrelatedTag = "rank-none-" + suffix();
        interestService.setWeight(uid, interestTag, 1.0);
        interestService.setWeight(uid, fillerTag, 1_000_000.0);

        Ad relevant = createAd("相关低出价-" + suffix(), interestTag, "CPM", 1.0);
        Ad irrelevantHigh = createAd("无命中高出价-" + suffix(), unrelatedTag, "CPM", 1_000_000.0);

        AdResponse response = adServeService.serve(uid, "news-banner-1", Set.of(), "");
        assertThat(response.getAdId()).isEqualTo(relevant.getId());
        assertThat(response.getAdId()).isNotEqualTo(irrelevantHigh.getId());
        assertThat(response.getMatchReason()).isEqualTo("兴趣标签: " + interestTag);
    }

    @Test
    void contextHitUsesJaccardAndRelevanceGate() {
        String uid = "rank-context-" + UUID.randomUUID();
        String contextTag = "rank-context-tag-" + suffix();
        String extraTag = "rank-context-extra-" + suffix();
        String unrelatedTag = "rank-context-none-" + suffix();
        Ad contextRelevant = createAd("上下文低出价-" + suffix(),
            contextTag + "," + extraTag, "CPM", 1.0);
        Ad irrelevantHigh = createAd("上下文无命中高出价-" + suffix(), unrelatedTag, "CPM", 1_000_000.0);

        AdResponse response = adServeService.serve(uid, "news-banner-1", Set.of(), contextTag);
        assertThat(response.getAdId()).isEqualTo(contextRelevant.getId());
        assertThat(response.getAdId()).isNotEqualTo(irrelevantHigh.getId());
        assertThat(response.getMatchReason()).isEqualTo("上下文匹配: " + contextTag);
    }

    @Test
    void equalRelevantScoresRotateByUidHashAndServeCount() {
        String uid = "rank-tie-" + UUID.randomUUID();
        String tag = "rank-tie-tag-" + suffix();
        interestService.setWeight(uid, tag, 10.0);
        Ad a = createAd("同分广告A-" + suffix(), tag, "CPM", 1_000_000_000.0);
        Ad b = createAd("同分广告B-" + suffix(), tag, "CPM", 1_000_000_000.0);
        List<Ad> tied = List.of(a, b).stream().sorted(Comparator.comparing(Ad::getId)).toList();

        int start = (int) Math.floorMod((long) Objects.hashCode(uid), (long) tied.size());
        for (int i = 0; i < 3; i++) {
            AdResponse response = adServeService.serve(uid, "news-banner-1");
            int expectedIndex = (int) Math.floorMod((long) Objects.hashCode(uid) + i, (long) tied.size());
            assertThat(response.getAdId()).isEqualTo(tied.get(expectedIndex).getId());
            assertThat(response.getMatchReason()).isEqualTo("兴趣标签: " + tag);
        }
        assertThat(start).isBetween(0, 1);
        assertThat(requestLogRepository.countByUid(uid)).isEqualTo(3);
    }

    @Test
    void allCandidatesExcludedReturnsNullWithoutLog() {
        String uid = "rank-empty-" + UUID.randomUUID();
        List<Ad> pool = AdScoreCalculator.candidatePool(adRepository.findByStatus("APPROVED"));
        Set<Long> allIds = pool.stream().map(Ad::getId).collect(java.util.stream.Collectors.toSet());

        AdResponse response = adServeService.serve(uid, "news-banner-1", allIds, "");

        assertThat(response).isNull();
        assertThat(requestLogRepository.countByUid(uid)).isZero();
        List<AdRequestLog> logs = requestLogRepository.findByUidAndCreatedAtAfter(
            uid, java.time.LocalDateTime.now().minusMinutes(1));
        assertThat(logs).isEmpty();
    }
}
