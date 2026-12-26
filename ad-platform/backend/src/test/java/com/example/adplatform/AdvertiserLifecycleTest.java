package com.example.adplatform;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.service.AdServeService;
import com.example.adplatform.service.AuthService;
import com.example.adplatform.service.InterestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
class AdvertiserLifecycleTest {
    @Autowired MockMvc mockMvc;
    @Autowired AuthService authService;
    @Autowired AdRepository adRepository;
    @Autowired AdServeService adServeService;
    @Autowired InterestService interestService;

    private String token(String username) {
        return authService.login(username, "123456").getToken();
    }

    private Ad createAd(String title, String tag, long memberId, String status, double budget) {
        return createAd(title, tag, memberId, status, budget, 1.0);
    }

    private Ad createAd(String title, String tag, long memberId, String status, double budget, double bidPrice) {
        Ad ad = new Ad();
        ad.setTitle(title);
        ad.setCreativeUrl("/uploads/lifecycle-test.png");
        ad.setBudget(budget);
        ad.setBillingType("CPC");
        ad.setBidPrice(bidPrice);
        ad.setTargetTags(tag);
        ad.setStatus(status);
        ad.setMemberId(memberId);
        return adRepository.save(ad);
    }

    @Test
    void pauseStopsServingAndResumeRestoresIt() throws Exception {
        String uid = "lifecycle-" + UUID.randomUUID();
        String tag = "tag" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        interestService.setWeight(uid, tag, 10.0);
        // 不同出价避免同分轮播影响“暂停 -> 下一候选 / 恢复 -> 首选”的确定性验证
        Ad first = createAd("生命周期广告A-" + UUID.randomUUID(), tag, 1L, "APPROVED", 100.0, 2.0);
        Ad second = createAd("生命周期广告B-" + UUID.randomUUID(), tag, 1L, "APPROVED", 100.0, 1.0);
        String advertiser = token("advertiser");

        assertThat(adServeService.serve(uid, "news-banner-1").getAdId()).isEqualTo(first.getId());
        mockMvc.perform(post("/api/advertiser/ads/" + first.getId() + "/pause").header("X-Token", advertiser))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PAUSED"));
        assertThat(adServeService.serve(uid, "news-banner-1").getAdId()).isEqualTo(second.getId());

        mockMvc.perform(post("/api/advertiser/ads/" + first.getId() + "/resume").header("X-Token", advertiser))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("APPROVED"));
        assertThat(adServeService.serve(uid, "news-banner-1").getAdId()).isEqualTo(first.getId());
    }

    @Test
    void adminCanPauseResumeAndTopupAnyAd() throws Exception {
        String admin = token("admin");
        String tag = "tag" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        // memberId=2 表示不属于任何投放商账号名下的广告；管理员仍应能管理
        Ad ad = createAd("管理员可操作广告-" + UUID.randomUUID(), tag, 2L, "APPROVED", 5.0);

        mockMvc.perform(post("/api/advertiser/ads/" + ad.getId() + "/pause").header("X-Token", admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("PAUSED"));
        mockMvc.perform(post("/api/advertiser/ads/" + ad.getId() + "/topup").header("X-Token", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":2.5}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.budget").value(7.5));
        mockMvc.perform(post("/api/advertiser/ads/" + ad.getId() + "/resume").header("X-Token", admin))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    void topupAmountsStatesAndOwnershipAreValidated() throws Exception {
        String advertiser = token("advertiser");
        String provider = token("provider");
        String tag = "tag" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        Ad owned = createAd("加预算广告-" + UUID.randomUUID(), tag, 1L, "APPROVED", 0.0);
        Ad pending = createAd("待审核广告-" + UUID.randomUUID(), tag, 1L, "PENDING", 5.0);
        Ad otherOwner = createAd("他人广告-" + UUID.randomUUID(), tag, 2L, "APPROVED", 5.0);

        for (String amount : new String[]{"0", "1.234", "1000001", "\"abc\""}) {
            mockMvc.perform(post("/api/advertiser/ads/" + owned.getId() + "/topup")
                    .header("X-Token", advertiser).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"amount\":" + amount + "}"))
                .andExpect(status().isBadRequest());
        }
        mockMvc.perform(post("/api/advertiser/ads/" + owned.getId() + "/topup")
                .header("X-Token", advertiser).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest());
        assertThat(adRepository.findById(owned.getId()).orElseThrow().getBudget()).isEqualTo(0.0);

        mockMvc.perform(post("/api/advertiser/ads/" + owned.getId() + "/topup")
                .header("X-Token", advertiser).contentType(MediaType.APPLICATION_JSON).content("{\"amount\":3.5}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.budget").value(3.5));
        mockMvc.perform(post("/api/advertiser/ads/" + owned.getId() + "/pause").header("X-Token", advertiser))
            .andExpect(status().isOk());
        mockMvc.perform(post("/api/advertiser/ads/" + owned.getId() + "/topup")
                .header("X-Token", advertiser).contentType(MediaType.APPLICATION_JSON).content("{\"amount\":1.5}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.budget").value(5.0));
        mockMvc.perform(post("/api/advertiser/ads/" + owned.getId() + "/resume").header("X-Token", advertiser))
            .andExpect(status().isOk());

        mockMvc.perform(post("/api/advertiser/ads/" + pending.getId() + "/topup")
                .header("X-Token", advertiser).contentType(MediaType.APPLICATION_JSON).content("{\"amount\":1}"))
            .andExpect(status().isConflict());
        mockMvc.perform(post("/api/advertiser/ads/" + pending.getId() + "/pause").header("X-Token", advertiser))
            .andExpect(status().isConflict());
        mockMvc.perform(post("/api/advertiser/ads/" + owned.getId() + "/resume").header("X-Token", advertiser))
            .andExpect(status().isConflict());

        mockMvc.perform(post("/api/advertiser/ads/" + otherOwner.getId() + "/topup")
                .header("X-Token", advertiser).contentType(MediaType.APPLICATION_JSON).content("{\"amount\":1}"))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/advertiser/ads/" + owned.getId() + "/pause").header("X-Token", provider))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/advertiser/ads/" + owned.getId() + "/topup")
                .header("X-Token", provider).contentType(MediaType.APPLICATION_JSON).content("{\"amount\":1}"))
            .andExpect(status().isForbidden());
    }
}
