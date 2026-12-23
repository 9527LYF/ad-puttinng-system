package com.example.adplatform;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.AdRequestLogRepository;
import com.example.adplatform.service.AdScoreCalculator;
import com.example.adplatform.service.AuthService;
import com.example.adplatform.service.InterestService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
class AdminScorePreviewTest {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired AuthService authService;
    @Autowired InterestService interestService;
    @Autowired AdRepository adRepository;
    @Autowired AdRequestLogRepository requestLogRepository;

    private static String tag(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    }

    private Ad createAd(String targetTags, String billingType, double bidPrice) {
        Ad ad = new Ad();
        ad.setMemberId(1L);
        ad.setTitle("评分试算广告-" + UUID.randomUUID());
        ad.setCreativeUrl("/uploads/preview-test.png");
        ad.setBudget(100.0);
        ad.setBillingType(billingType);
        ad.setBidPrice(bidPrice);
        ad.setTargetTags(targetTags);
        ad.setStatus("APPROVED");
        return adRepository.save(ad);
    }

    @Test
    void previewShowsRawAndNormalizedScoresWithoutWritingLogs() throws Exception {
        String uid = "preview-" + UUID.randomUUID();
        String tagA = tag("prefA");
        String tagB = tag("prefB");
        interestService.setWeight(uid, tagA, 2.0, "admin", "试算测试");
        interestService.setWeight(uid, tagB, 8.0, "admin", "试算测试");
        Ad target = createAd(tagA + "," + tagB, "CPM", 10.0);
        String admin = authService.login("admin", "123456").getToken();
        long logsBefore = requestLogRepository.count();
        int poolSize = AdScoreCalculator.candidatePool(adRepository.findByStatus("APPROVED")).size();

        MvcResult result = mockMvc.perform(get("/api/admin/users/{uid}/score-preview", uid)
                .queryParam("contextTag", tagA)
                .header("X-Token", admin))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsByteArray());

        assertThat(root.get("uid").asText()).isEqualTo(uid);
        assertThat(root.get("contextTag").asText()).isEqualTo(tagA);
        assertThat(root.get("scoringMode").asText()).isEqualTo("RELEVANT");
        assertThat(root.get("candidates").size()).isEqualTo(poolSize);
        JsonNode first = root.get("candidates").get(0);
        assertThat(first.get("adId").asLong()).isEqualTo(target.getId());
        assertThat(first.get("interestRaw").asDouble()).isEqualTo(10.0);
        assertThat(first.get("interestNorm").asDouble()).isCloseTo(1.0, within(1e-9));
        assertThat(first.get("contextRaw").asInt()).isEqualTo(1);
        assertThat(first.get("contextNorm").asDouble()).isCloseTo(0.5, within(1e-9));
        assertThat(first.get("bidRaw").asDouble()).isEqualTo(10.0);
        double bidNorm = first.get("bidNorm").asDouble();
        assertThat(bidNorm).isBetween(Math.nextDown(0.0), 1.0);
        double total = first.get("totalScore").asDouble();
        assertThat(total).isCloseTo(0.6 * 1.0 + 0.2 * 0.5 + 0.2 * bidNorm, within(1e-6));
        assertThat(first.get("relevant").asBoolean()).isTrue();
        assertThat(first.get("interestHit").asBoolean()).isTrue();
        assertThat(first.get("contextHit").asBoolean()).isTrue();
        assertThat(first.get("matchedInterests").size()).isEqualTo(2);
        assertThat(first.get("matchedContextTags").get(0).asText()).isEqualTo(tagA);
        assertThat(first.get("matchReason").asText()).isEqualTo("兴趣标签: " + tagB);
        assertThat(requestLogRepository.count()).isEqualTo(logsBefore);

        String noneUid = "preview-none-" + UUID.randomUUID();
        MvcResult noneResult = mockMvc.perform(get("/api/admin/users/{uid}/score-preview", noneUid)
                .header("X-Token", admin))
            .andExpect(status().isOk())
            .andReturn();
        JsonNode none = objectMapper.readTree(noneResult.getResponse().getContentAsByteArray());
        assertThat(none.get("scoringMode").asText()).isEqualTo("EXPLORATION");
        assertThat(none.get("contextTag").asText()).isEmpty();
        assertThat(none.get("candidates").size()).isEqualTo(poolSize);
        for (JsonNode node : none.get("candidates")) {
            assertThat(node.get("relevant").asBoolean()).isFalse();
            assertThat(node.get("contextRaw").asInt()).isZero();
            assertThat(node.get("contextNorm").asDouble()).isZero();
        }
        assertThat(requestLogRepository.count()).isEqualTo(logsBefore);
    }

    @Test
    void previewRequiresAdmin() throws Exception {
        String advertiser = authService.login("advertiser", "123456").getToken();
        mockMvc.perform(get("/api/admin/users/U001/score-preview"))
            .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/users/U001/score-preview")
                .header("X-Token", advertiser))
            .andExpect(status().isForbidden());
    }
}
