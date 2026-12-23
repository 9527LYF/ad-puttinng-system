package com.example.adplatform;

import com.example.adplatform.entity.InterestAudit;
import com.example.adplatform.entity.UserInterest;
import com.example.adplatform.service.AuthService;
import com.example.adplatform.service.IdentityService;
import com.example.adplatform.service.InterestService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
class InterestOnboardingTest {
    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired IdentityService identityService;
    @Autowired InterestService interestService;
    @Autowired AuthService authService;

    private String register(String prefix) {
        return identityService.register(prefix + "-" + UUID.randomUUID(), "Test123456");
    }

    private JsonNode optionsJson() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/identity/interest-options"))
            .andExpect(status().isOk())
            .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsByteArray());
    }

    private List<String> optionTags() throws Exception {
        List<String> tags = new ArrayList<>();
        for (JsonNode node : optionsJson()) tags.add(node.get("tag").asText());
        return tags;
    }

    private String json(Map<String, Object> body) throws Exception {
        return objectMapper.writeValueAsString(body);
    }

    @Test
    void optionsMatchAdvertiserCatalogAndRegisterCanOnboardOnce() throws Exception {
        JsonNode options = optionsJson();
        assertThat(options.isArray()).isTrue();
        assertThat(options.size()).isGreaterThanOrEqualTo(2);
        for (JsonNode row : options) {
            String tag = row.get("tag").asText();
            assertThat(tag).isNotBlank().doesNotContain("?");
            assertThat(tag).doesNotStartWith("zzz-").doesNotStartWith("stage2-");
        }
        String advertiser = authService.login("advertiser", "123456").getToken();
        MvcResult advertiserResult = mockMvc.perform(get("/api/advertiser/tags")
                .header("X-Token", advertiser))
            .andExpect(status().isOk())
            .andReturn();
        assertThat(objectMapper.readTree(advertiserResult.getResponse().getContentAsByteArray()))
            .isEqualTo(options);

        String token = register("onboard");
        String uid = identityService.resolveUid(token);
        List<String> picked = List.of(optionTags().get(0), optionTags().get(1));
        String body = json(Map.of("token", token, "tags", picked));

        mockMvc.perform(post("/api/identity/onboarding")
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ok").value(true))
            .andExpect(jsonPath("$.tags.length()").value(2));

        List<UserInterest> rows = interestService.allInterests(uid);
        assertThat(rows).hasSize(2);
        assertThat(rows).extracting(UserInterest::getTag).containsExactlyInAnyOrderElementsOf(picked);
        assertThat(rows).extracting(UserInterest::getWeight).containsOnly(1.0);
        assertThat(rows).extracting(UserInterest::getSource).containsOnly("MANUAL");
        List<InterestAudit> audits = interestService.audits(uid);
        assertThat(audits).hasSize(2);
        assertThat(audits).extracting(InterestAudit::getOperator).containsOnly("onboarding");
        assertThat(audits).extracting(InterestAudit::getReason).containsOnly("新用户引导标签");
        assertThat(audits).extracting(InterestAudit::getAction).containsOnly("ADD");

        mockMvc.perform(post("/api/identity/onboarding")
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.ok").value(false));
        List<UserInterest> after = interestService.allInterests(uid);
        assertThat(after).hasSize(2);
        assertThat(after).extracting(UserInterest::getWeight).containsOnly(1.0);
        assertThat(interestService.audits(uid)).hasSize(2);
    }

    @Test
    void onboardingValidatesAuthInputAndDoesNotOverwriteExistingInterests() throws Exception {
        String token = register("onboard-invalid");
        String uid = identityService.resolveUid(token);
        List<String> allowed = optionTags();

        List<String> eleven = new ArrayList<>();
        for (int i = 0; i < 11; i++) eleven.add("t" + i);
        List<Map<String, Object>> invalidClient = List.of(
            Map.of("token", token, "tags", List.of()),
            Map.of("token", token, "tags", List.of("不存在的兴趣标签-xyz")),
            Map.of("token", token, "tags", List.of(allowed.get(0), allowed.get(0))),
            Map.of("token", token, "tags", eleven)
        );
        for (Map<String, Object> payload : invalidClient) {
            mockMvc.perform(post("/api/identity/onboarding")
                    .contentType(MediaType.APPLICATION_JSON).content(json(payload)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.ok").value(false));
        }
        List<Map<String, Object>> invalidAuth = List.of(
            Map.of("token", "invalid.token.value", "tags", List.of(allowed.get(0))),
            Map.of("tags", List.of(allowed.get(0)))
        );
        for (Map<String, Object> payload : invalidAuth) {
            mockMvc.perform(post("/api/identity/onboarding")
                    .contentType(MediaType.APPLICATION_JSON).content(json(payload)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.ok").value(false));
        }
        assertThat(interestService.allInterests(uid)).isEmpty();

        String existingToken = register("onboard-existing");
        String existingUid = identityService.resolveUid(existingToken);
        String existingTag = allowed.get(0);
        interestService.setWeight(existingUid, existingTag, 5.0, "admin", "人工校准");
        mockMvc.perform(post("/api/identity/onboarding")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("token", existingToken, "tags", List.of(allowed.get(1))))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.ok").value(false));
        List<UserInterest> rows = interestService.allInterests(existingUid);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getTag()).isEqualTo(existingTag);
        assertThat(rows.get(0).getWeight()).isEqualTo(5.0);
        assertThat(interestService.audits(existingUid)).hasSize(1);
    }
}
