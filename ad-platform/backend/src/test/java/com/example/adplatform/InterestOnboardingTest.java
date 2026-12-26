package com.example.adplatform;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.InterestAudit;
import com.example.adplatform.entity.UserInterest;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.service.AdScoreCalculator;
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

import java.util.HashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
    @Autowired AdRepository adRepository;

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

    private Ad createActiveAd(String targetTags) {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        Ad ad = new Ad();
        ad.setMemberId(1L);
        ad.setTitle("标签覆盖测试广告-" + suffix);
        ad.setCreativeUrl("/products/real/gadget-04.jpg");
        ad.setBudget(100.0);
        ad.setBillingType("CPC");
        ad.setBidPrice(1.0);
        ad.setTargetTags(targetTags);
        ad.setStatus("APPROVED");
        return adRepository.saveAndFlush(ad);
    }

    @Test
    void offeredOptionsAreCoveredByActiveAdsAndRegisterCanOnboardOnce() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String tagA = "引导A-" + suffix;
        String tagB = "引导B-" + suffix;
        String owner = "guide-owner-" + UUID.randomUUID();
        interestService.setWeight(owner, tagA, 1.0, "admin", "测试引导标签");
        interestService.setWeight(owner, tagB, 1.0, "admin", "测试引导标签");
        createActiveAd(tagA + "," + tagB);

        JsonNode options = optionsJson();
        assertThat(options.isArray()).isTrue();
        assertThat(optionTags()).contains(tagA, tagB);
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
        JsonNode advertiserTags = objectMapper.readTree(advertiserResult.getResponse().getContentAsByteArray());
        Set<String> advertiserTagSet = new HashSet<>();
        for (JsonNode node : advertiserTags) advertiserTagSet.add(node.get("tag").asText());
        Set<String> activeTargets = new HashSet<>();
        for (Ad ad : AdScoreCalculator.candidatePool(adRepository.findByStatus("APPROVED"))) {
            for (String part : ad.getTargetTags().split(",")) {
                String tag = part.trim();
                if (!tag.isEmpty()) activeTargets.add(tag);
            }
        }
        for (JsonNode row : options) {
            String tag = row.get("tag").asText();
            assertThat(advertiserTagSet).as("广告主目录包含引导选项 %s", tag).contains(tag);
            assertThat(activeTargets).as("引导选项 %s 有可投广告覆盖", tag).contains(tag);
        }

        String token = register("onboard");
        String uid = identityService.resolveUid(token);
        List<String> picked = List.of(tagA, tagB);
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
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String tag = "引导V-" + suffix;
        String owner = "guide-owner-" + UUID.randomUUID();
        interestService.setWeight(owner, tag, 1.0, "admin", "测试引导标签");
        createActiveAd(tag);
        assertThat(optionTags()).contains(tag);

        String token = register("onboard-invalid");
        String uid = identityService.resolveUid(token);
        List<String> allowed = List.of(tag);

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
                .content(json(Map.of("token", existingToken, "tags", List.of(allowed.get(0))))))
            .andExpect(status().isConflict())
            .andExpect(jsonPath("$.ok").value(false));
        List<UserInterest> rows = interestService.allInterests(existingUid);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).getTag()).isEqualTo(existingTag);
        assertThat(rows.get(0).getWeight()).isEqualTo(5.0);
        assertThat(interestService.audits(existingUid)).hasSize(1);
    }

    @Test
    void activeAdTagsAppearInCatalogWithoutAnyUserInterest() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String coldTag = "冷启动-" + suffix;
        // 没有任何 user_interest 记录，只有一条可投广告：目录（广告主标签 + 引导选项）仍应包含该标签
        createActiveAd(coldTag);
        assertThat(optionTags()).contains(coldTag);

        String advertiser = authService.login("advertiser", "123456").getToken();
        MvcResult res = mockMvc.perform(get("/api/advertiser/tags").header("X-Token", advertiser))
            .andExpect(status().isOk())
            .andReturn();
        Set<String> advertiserTags = new HashSet<>();
        for (JsonNode node : objectMapper.readTree(res.getResponse().getContentAsByteArray())) {
            advertiserTags.add(node.get("tag").asText());
        }
        assertThat(advertiserTags).contains(coldTag);
    }

    @Test
    void uncoveredTagIsHiddenFromOnboardingOptionsUntilAnActiveAdCoversIt() throws Exception {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String uncoveredTag = "未覆盖-" + suffix;
        String owner = "coverage-owner-" + UUID.randomUUID();
        interestService.setWeight(owner, uncoveredTag, 1.0, "admin", "验证未覆盖标签");

        String admin = authService.login("admin", "123456").getToken();
        MvcResult adv = mockMvc.perform(get("/api/advertiser/tags").header("X-Token", admin))
            .andExpect(status().isOk())
            .andReturn();
        Set<String> advTags = new HashSet<>();
        for (JsonNode row : objectMapper.readTree(adv.getResponse().getContentAsByteArray())) {
            advTags.add(row.get("tag").asText());
        }
        assertThat(advTags).contains(uncoveredTag);
        assertThat(optionTags()).doesNotContain(uncoveredTag);

        Ad ad = new Ad();
        ad.setMemberId(1L);
        ad.setTitle("标签覆盖测试广告-" + suffix);
        ad.setCreativeUrl("/products/real/gadget-04.jpg");
        ad.setBudget(100.0);
        ad.setBillingType("CPC");
        ad.setBidPrice(1.0);
        ad.setTargetTags(uncoveredTag);
        ad.setStatus("APPROVED");
        adRepository.saveAndFlush(ad);

        assertThat(optionTags()).contains(uncoveredTag);
    }
}
