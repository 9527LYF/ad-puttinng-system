package com.example.adplatform;

import com.example.adplatform.config.ApiSigner;
import com.example.adplatform.entity.Ad;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.service.IdentityService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
class AdServeContextApiTest {
    private static final String KEY = "newsmedia-key";
    private static final String SECRET = "newsmedia-secret";
    private static final String URI = "/api/ads/serve";

    @Autowired MockMvc mockMvc;
    @Autowired IdentityService identityService;
    @Autowired AdRepository adRepository;

    private Ad createAd(String title, String targetTags, double bidPrice) {
        Ad ad = new Ad();
        ad.setMemberId(1L);
        ad.setTitle(title);
        ad.setCreativeUrl("/uploads/context-api-test.png");
        ad.setBudget(100.0);
        ad.setBillingType("CPM");
        ad.setBidPrice(bidPrice);
        ad.setTargetTags(targetTags);
        ad.setStatus("APPROVED");
        return adRepository.save(ad);
    }

    @Test
    void signedServeAcceptsChineseContextTagAndAppliesContextGate() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String contextTag = "上下文" + suffix;
        Ad contextRelevant = createAd("中文上下文命中-" + suffix, contextTag + ",额外" + suffix, 1.0);
        Ad highBidNoHit = createAd("中文上下文无命中-" + suffix, "其他" + suffix, 1_000_000.0);

        String token = identityService.register("ctx-api-" + suffix, "Test123456");
        long ts = System.currentTimeMillis();
        String rawQuery = "slotId=news-banner-1&token=" + token
            + "&contextTags=" + URLEncoder.encode(contextTag, StandardCharsets.UTF_8);
        String signature = ApiSigner.sign(SECRET, "GET", URI, rawQuery, ts, "");

        mockMvc.perform(get(URI)
                .queryParam("slotId", "news-banner-1")
                .queryParam("token", token)
                .queryParam("contextTags", contextTag)
                .header("X-Api-Key", KEY)
                .header("X-Timestamp", String.valueOf(ts))
                .header("X-Signature", signature))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ad.adId").value(contextRelevant.getId()))
            .andExpect(jsonPath("$.ad.matchReason").value("上下文匹配: " + contextTag));
    }
}
