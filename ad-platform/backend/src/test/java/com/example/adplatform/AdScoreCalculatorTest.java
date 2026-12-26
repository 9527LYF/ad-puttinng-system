package com.example.adplatform;

import com.example.adplatform.dto.AdScoreBreakdown;
import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.UserInterest;
import com.example.adplatform.service.AdScoreCalculator;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class AdScoreCalculatorTest {

    private static Ad ad(long id, String targetTags, String billingType, double bidPrice) {
        Ad ad = new Ad();
        ad.setId(id);
        ad.setMemberId(1L);
        ad.setTitle("测试广告" + id);
        ad.setCreativeUrl("/uploads/score-test.png");
        ad.setBudget(100.0);
        ad.setBillingType(billingType);
        ad.setBidPrice(bidPrice);
        ad.setTargetTags(targetTags);
        ad.setStatus("APPROVED");
        return ad;
    }

    private static UserInterest interest(String tag, double weight) {
        return new UserInterest("U-test", tag, weight);
    }

    @Test
    void candidatePoolExcludesAdsWithAnyLocalTestResidueTag() {
        Ad regular = ad(1L, "图书,阅读", "CPC", 1.0);
        Ad zzzFirst = ad(2L, "zzz-stage2,图书", "CPC", 1.0);
        Ad zzzLater = ad(3L, "阅读, zzz-4b-topup", "CPC", 1.0);
        Ad stage2First = ad(4L, "stage2-report,阅读", "CPC", 1.0);
        Ad stage2Later = ad(5L, "图书, stage2-idempotency", "CPC", 1.0);

        List<Ad> pool = AdScoreCalculator.candidatePool(
            List.of(stage2Later, zzzLater, regular, stage2First, zzzFirst));

        assertThat(pool).containsExactly(regular);
    }

    @Test
    void exposesRawAndNormalizedScoresUsingJaccardContext() {
        Ad cpcHigh = ad(1L, "手机, 数码,电脑", "CPC", 2.0);
        Ad cpcLow = ad(2L, "图书,阅读", "CPC", 1.0);
        List<UserInterest> interests = List.of(
            interest("手机", 4.0),
            interest("数码", 2.0),
            interest("????", 99.0),
            interest("运动", 0.0),
            interest("户外", -3.0)
        );
        Set<String> context = AdScoreCalculator.parseContextTags("数码,电脑");

        List<AdScoreBreakdown> rows = AdScoreCalculator.scoreAll(
            List.of(cpcHigh, cpcLow), interests, context);

        AdScoreBreakdown first = rows.get(0);
        assertThat(first.getInterestRaw()).isEqualTo(6.0);
        assertThat(first.getInterestNorm()).isEqualTo(1.0);
        assertThat(first.getMatchedInterests())
            .extracting(m -> m.get("tag"))
            .containsExactly("手机", "数码");
        assertThat(first.getContextRaw()).isEqualTo(2);
        assertThat(first.getContextNorm()).isCloseTo(2.0 / 3.0, within(1e-9));
        assertThat(first.getBidRaw()).isEqualTo(2.0);
        assertThat(first.getBidNorm()).isEqualTo(1.0);
        assertThat(first.getTotalScore()).isCloseTo(0.933333, within(1e-6));
        assertThat(first.isRelevant()).isTrue();
        assertThat(first.getMatchReason()).isEqualTo("兴趣标签: 手机");

        AdScoreBreakdown second = rows.get(1);
        assertThat(second.getInterestRaw()).isZero();
        assertThat(second.getInterestNorm()).isZero();
        assertThat(second.getContextRaw()).isZero();
        assertThat(second.getContextNorm()).isZero();
        assertThat(second.getBidRaw()).isEqualTo(1.0);
        assertThat(second.getBidNorm()).isEqualTo(0.5);
        assertThat(second.getTotalScore()).isCloseTo(0.1, within(1e-9));
        assertThat(second.isRelevant()).isFalse();
        assertThat(second.getMatchReason()).isEqualTo("通用推荐");
    }

    @Test
    void separatesCpcAndCpmBidBaselinesAndUnknownBillingType() {
        List<Ad> ads = List.of(
            ad(11L, "手机", "CPC", 2.0),
            ad(12L, "手机", "CPC", 1.0),
            ad(13L, "手机", "CPM", 100.0),
            ad(14L, "手机", "CPM", 50.0),
            ad(15L, "手机", "OTHER", 1000.0)
        );

        List<AdScoreBreakdown> rows = AdScoreCalculator.scoreAll(
            ads, List.of(interest("手机", 1.0)), Set.of());

        assertThat(rows).extracting(AdScoreBreakdown::getBidNorm)
            .containsExactly(1.0, 0.5, 1.0, 0.5, 0.0);
        assertThat(rows).extracting(AdScoreBreakdown::getInterestNorm)
            .containsOnly(1.0);
        assertThat(rows).extracting(AdScoreBreakdown::getTotalScore)
            .containsExactly(0.8, 0.7, 0.8, 0.7, 0.6);
        assertThat(rows.get(4).getMatchReason()).isEqualTo("兴趣标签: 手机");
    }

    @Test
    void parsesAtMostTwentyContextTagsAndIgnoresDirtyItems() {
        List<String> raw = new ArrayList<>();
        raw.add(" ?bad ");
        raw.add(" 手机 ");
        raw.add("");
        raw.add("数码");
        for (int i = 0; i < 30; i++) raw.add("t" + i);

        Set<String> parsed = AdScoreCalculator.parseContextTags(String.join(",", raw));

        assertThat(parsed).hasSize(20);
        assertThat(parsed).extracting(t -> t).startsWith("手机", "数码");
        assertThat(parsed).doesNotContain("?bad", "t18", "t19");
        assertThat(parsed).contains("t17");
        assertThat(AdScoreCalculator.parseContextTags("   ")).isEmpty();
    }

    @Test
    void contextOnlyHitIsRelevantAndHasContextReason() {
        Ad contextHit = ad(21L, "手机", "CPM", 10.0);
        Ad noHit = ad(22L, "数码", "CPM", 100.0);

        List<AdScoreBreakdown> rows = AdScoreCalculator.scoreAll(
            List.of(contextHit, noHit), List.of(), AdScoreCalculator.parseContextTags("手机"));

        assertThat(rows.get(0).isContextHit()).isTrue();
        assertThat(rows.get(0).isInterestHit()).isFalse();
        assertThat(rows.get(0).isRelevant()).isTrue();
        assertThat(rows.get(0).getContextRaw()).isEqualTo(1);
        assertThat(rows.get(0).getContextNorm()).isEqualTo(1.0);
        assertThat(rows.get(0).getMatchReason()).isEqualTo("上下文匹配: 手机");
        assertThat(rows.get(1).isRelevant()).isFalse();
        assertThat(rows.get(1).getContextRaw()).isZero();
        assertThat(rows.get(1).getMatchReason()).isEqualTo("通用推荐");
    }
}
