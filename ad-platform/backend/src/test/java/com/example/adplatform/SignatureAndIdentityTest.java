package com.example.adplatform;

import com.example.adplatform.config.ApiSigner;
import com.example.adplatform.repository.UserInterestRepository;
import com.example.adplatform.service.IdentityService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class SignatureAndIdentityTest {
    private static final String KEY = "newsmedia-key";
    private static final String SECRET = "newsmedia-secret";
    private static final String ECOMMERCE_KEY = "ecommerce-key";
    private static final String ECOMMERCE_SECRET = "ecommerce-secret";
    private static final String SERVE_URI = "/api/ads/serve";
    private static final String BROWSE_URI = "/api/events/browse";

    @Autowired MockMvc mockMvc;
    @Autowired IdentityService identityService;
    @Autowired UserInterestRepository userInterestRepository;

    private MockHttpServletRequestBuilder signed(MockHttpServletRequestBuilder builder,
                                                 String method, String uri, String query, String body, long ts) {
        return signedWith(KEY, SECRET, builder, method, uri, query, body, ts);
    }

    private MockHttpServletRequestBuilder signedEcommerce(MockHttpServletRequestBuilder builder,
                                                           String method, String uri, String query,
                                                           String body, long ts) {
        return signedWith(ECOMMERCE_KEY, ECOMMERCE_SECRET, builder, method, uri, query, body, ts);
    }

    private MockHttpServletRequestBuilder signedWith(String key, String secret,
                                                     MockHttpServletRequestBuilder builder,
                                                     String method, String uri, String query,
                                                     String body, long ts) {
        String signature = ApiSigner.sign(secret, method, uri, query, ts, body);
        return builder.header("X-Api-Key", key)
            .header("X-Timestamp", String.valueOf(ts))
            .header("X-Signature", signature);
    }

    @Test
    void missingOrUnknownApiKeyReturns401() throws Exception {
        mockMvc.perform(get(SERVE_URI).queryParam("slotId", "news-banner-1"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error").value("missing api key"));

        mockMvc.perform(get(SERVE_URI).queryParam("slotId", "news-banner-1")
                .header("X-Api-Key", "unknown-key"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error").value("unknown api key"));
    }

    @Test
    void tamperedQueryOrBodyAndExpiredTimestampReturn401() throws Exception {
        long now = System.currentTimeMillis();
        String query = "slotId=news-banner-1";

        // 合法签名通过
        mockMvc.perform(signed(get(SERVE_URI).queryParam("slotId", "news-banner-1"),
                "GET", SERVE_URI, query, null, now))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.identifiedBy").value("manual"));

        // 签名基于 news-banner-1，请求改成 feed-card-1
        mockMvc.perform(signed(get(SERVE_URI).queryParam("slotId", "feed-card-1"),
                "GET", SERVE_URI, query, null, now))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error").value("invalid signature"));

        // 过期时间戳
        long expired = now - 6 * 60 * 1000L;
        mockMvc.perform(signed(get(SERVE_URI).queryParam("slotId", "news-banner-1"),
                "GET", SERVE_URI, query, null, expired))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error").value("invalid signature"));

        // POST body 篡改
        String body = "{\"platformUid\":\"U777\",\"tags\":[\"phone\"]}";
        String tampered = "{\"platformUid\":\"U778\",\"tags\":[\"phone\"]}";
        mockMvc.perform(signedEcommerce(post(BROWSE_URI).queryParam("token", "").contentType(MediaType.APPLICATION_JSON)
                    .content(tampered), "POST", BROWSE_URI, "token=", body, now))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error").value("invalid signature"));
    }

    @Test
    void optionsAndIdentityEndpointsAreNotSigned() throws Exception {
        mockMvc.perform(options(SERVE_URI).header("Origin", "http://localhost"))
            .andExpect(status().isOk());

        mockMvc.perform(get("/api/identity/users"))
            .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/identity/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.ok").value(false));
    }

    @Test
    void serveTokenBranchesValidInvalidAndEmpty() throws Exception {
        String username = "sig-id-" + UUID.randomUUID();
        String token = identityService.register(username, "Test123456");
        String uid = identityService.resolveUid(token);
        long now = System.currentTimeMillis();

        // 有效 token：只从 X-Token Header 读取，以 token 身份为准
        String validQuery = "slotId=news-banner-1";
        mockMvc.perform(signed(get(SERVE_URI)
                .queryParam("slotId", "news-banner-1").header("X-Token", token),
                "GET", SERVE_URI, validQuery, null, now))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.identifiedBy").value("token"))
            .andExpect(jsonPath("$.uid").value(uid));

        // 非空无效 token：401
        mockMvc.perform(signed(get(SERVE_URI)
                .queryParam("slotId", "news-banner-1").header("X-Token", "bad.token.value"),
                "GET", SERVE_URI, validQuery, null, now + 1))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error").value("token 无效或已过期"));

        // 空 token：旧 uid 演示路径
        mockMvc.perform(signed(get(SERVE_URI)
                .queryParam("slotId", "news-banner-1"),
                "GET", SERVE_URI, validQuery, null, now + 2))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.identifiedBy").value("manual"))
            .andExpect(jsonPath("$.uid").value("U001"));
    }

    @Test
    void browseTokenBranchesValidInvalidAndEmpty() throws Exception {
        String username = "sig-browse-" + UUID.randomUUID();
        String token = identityService.register(username, "Test123456");
        String uid = identityService.resolveUid(token);
        long now = System.currentTimeMillis();
        String body = "{\"platformUid\":\"U888\",\"tags\":[\"phone\"]}";
        String validBody = "{\"platformUid\":\"U888\",\"token\":\"" + token + "\",\"tags\":[\"phone\"]}";
        String invalidBody = "{\"platformUid\":\"U888\",\"token\":\"invalid\",\"tags\":[\"phone\"]}";

        // token 放在请求体（不进入 URL），平台按 token 解析 uid
        mockMvc.perform(signedEcommerce(post(BROWSE_URI)
                .contentType(MediaType.APPLICATION_JSON).content(validBody),
                "POST", BROWSE_URI, "", validBody, now))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ok").value(true))
            .andExpect(jsonPath("$.identifiedBy").value("token"))
            .andExpect(jsonPath("$.uid").value(uid));

        mockMvc.perform(signedEcommerce(post(BROWSE_URI)
                .contentType(MediaType.APPLICATION_JSON).content(invalidBody),
                "POST", BROWSE_URI, "", invalidBody, now))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error").value("token 无效或已过期"));

        mockMvc.perform(signedEcommerce(post(BROWSE_URI)
                .contentType(MediaType.APPLICATION_JSON).content(body),
                "POST", BROWSE_URI, "", body, now))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.identifiedBy").value("manual"))
            .andExpect(jsonPath("$.uid").value("U888"));
    }

    @Test
    void mediaMemberKeyCannotPostBrowseEventsEvenWithValidSignature() throws Exception {
        String uid = "forbidden-browse-" + UUID.randomUUID();
        String body = "{\"platformUid\":\"" + uid + "\",\"tags\":[\"手机\"]}";
        mockMvc.perform(signed(post(BROWSE_URI).contentType(MediaType.APPLICATION_JSON).content(body),
                "POST", BROWSE_URI, "", body, System.currentTimeMillis()))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error").value("仅电商会员可上报浏览事件"));
        org.assertj.core.api.Assertions.assertThat(userInterestRepository.findAllByPlatformUid(uid)).isEmpty();
    }

    @Test
    void pathVariantsCannotBypassSignatureFilter() throws Exception {
        // 仅带 API Key、不带签名：矩阵参数/尾部斜杠等路径变体都必须被过滤
        mockMvc.perform(get("/api/ads/serve;x=1").queryParam("slotId", "news-banner-1")
                .header("X-Api-Key", KEY))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/ads/serve/").queryParam("slotId", "news-banner-1")
                .header("X-Api-Key", KEY))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void replayingSameSignedRequestIsRejected() throws Exception {
        long now = System.currentTimeMillis();
        String tag = "replay-" + UUID.randomUUID().toString().substring(0, 8);
        String query = "slotId=news-banner-1&contextTags=" + tag;
        mockMvc.perform(signed(get(SERVE_URI).queryParam("slotId", "news-banner-1")
                .queryParam("contextTags", tag), "GET", SERVE_URI, query, null, now))
            .andExpect(status().isOk());
        mockMvc.perform(signed(get(SERVE_URI).queryParam("slotId", "news-banner-1")
                .queryParam("contextTags", tag), "GET", SERVE_URI, query, null, now))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error").value("replayed request"));
    }

    @Test
    void slotOwnershipAndUnknownSlotAreValidated() throws Exception {
        long now = System.currentTimeMillis();

        // 新闻 Key 请求信息流归属的 feed-card-1：不得拿到广告
        String crossQuery = "slotId=feed-card-1";
        mockMvc.perform(signed(get(SERVE_URI).queryParam("slotId", "feed-card-1"),
                "GET", SERVE_URI, crossQuery, null, now))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.error").value("该广告位不属于当前媒体"));

        // 平台未登记/停用的广告位返回空广告而不是其它媒体广告
        String unknownQuery = "slotId=unknown-slot-4c";
        mockMvc.perform(signed(get(SERVE_URI).queryParam("slotId", "unknown-slot-4c"),
                "GET", SERVE_URI, unknownQuery, null, now))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.reason").value("slot_unavailable"));
    }
}
