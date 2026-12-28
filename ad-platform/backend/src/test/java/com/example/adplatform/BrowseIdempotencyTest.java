package com.example.adplatform;

import com.example.adplatform.config.ApiSigner;
import com.example.adplatform.entity.UserInterest;
import com.example.adplatform.repository.BrowseRequestLogRepository;
import com.example.adplatform.repository.UserInterestRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class BrowseIdempotencyTest {
    private static final String BROWSE_URI = "/api/events/browse";
    @Autowired MockMvc mockMvc;
    @Autowired UserInterestRepository userInterestRepository;
    @Autowired BrowseRequestLogRepository requestLogRepository;

    private MockHttpServletRequestBuilder signed(MockHttpServletRequestBuilder builder, String body, long ts) {
        String signature = ApiSigner.sign("ecommerce-secret", "POST", BROWSE_URI, "", ts, body);
        return builder
            .header("X-Api-Key", "ecommerce-key")
            .header("X-Timestamp", String.valueOf(ts))
            .header("X-Signature", signature)
            .contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private double weight(String uid, String tag) {
        return userInterestRepository.findByPlatformUidOrderByWeightDesc(uid).stream()
            .filter(i -> tag.equals(i.getTag())).findFirst().map(UserInterest::getWeight).orElse(0.0);
    }

    @Test
    void sameRequestIdAddsInterestOnceAndReturnsDuplicate() throws Exception {
        String uid = "idem-" + UUID.randomUUID();
        String tag = "tag" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String requestId = "req-" + UUID.randomUUID();
        String body = String.format("{\"platformUid\":\"%s\",\"tags\":[\"%s\"],\"requestId\":\"%s\"}", uid, tag, requestId);
        long ts = System.currentTimeMillis();

        mockMvc.perform(signed(post(BROWSE_URI), body, ts))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ok").value(true))
            .andExpect(jsonPath("$.duplicate").doesNotExist());
        assertThat(weight(uid, tag)).isEqualTo(1.0);
        assertThat(requestLogRepository.existsByRequestId(requestId)).isTrue();

        // 重试同一 requestId 会重新签名（新时间戳），业务层幂等去重
        mockMvc.perform(signed(post(BROWSE_URI), body, ts + 1))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.duplicate").value(true));
        assertThat(weight(uid, tag)).isEqualTo(1.0);

        String body2 = body.replace(requestId, "req-" + UUID.randomUUID());
        mockMvc.perform(signed(post(BROWSE_URI), body2, ts + 2))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.duplicate").doesNotExist());
        assertThat(weight(uid, tag)).isEqualTo(2.0);
    }

    @Test
    void emptyRequestIdKeepsLegacyAddBehavior() throws Exception {
        String uid = "legacy-" + UUID.randomUUID();
        String tag = "tag" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String body = String.format("{\"platformUid\":\"%s\",\"tags\":[\"%s\"]}", uid, tag);
        long ts = System.currentTimeMillis();

        mockMvc.perform(signed(post(BROWSE_URI), body, ts)).andExpect(status().isOk());
        mockMvc.perform(signed(post(BROWSE_URI), body, ts + 1)).andExpect(status().isOk());
        assertThat(weight(uid, tag)).isEqualTo(2.0);
    }
}
