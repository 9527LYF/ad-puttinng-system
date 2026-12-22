package com.example.adplatform;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.Click;
import com.example.adplatform.entity.Impression;
import com.example.adplatform.entity.Settlement;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.ClickRepository;
import com.example.adplatform.repository.ImpressionRepository;
import com.example.adplatform.repository.SettlementRepository;
import com.example.adplatform.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class ReportOwnershipTest {
    @Autowired MockMvc mockMvc;
    @Autowired AuthService authService;
    @Autowired AdRepository adRepository;
    @Autowired ImpressionRepository impressionRepository;
    @Autowired ClickRepository clickRepository;
    @Autowired SettlementRepository settlementRepository;

    private Long adId;

    @BeforeEach
    void setUp() {
        impressionRepository.deleteAll();
        clickRepository.deleteAll();
        settlementRepository.deleteAll();
        adRepository.deleteAll();

        Ad ad = new Ad();
        ad.setTitle("报表归属测试广告");
        ad.setMemberId(1L);
        ad.setBillingType("CPC");
        ad.setBudget(100.0);
        ad.setBidPrice(3.0);
        ad.setStatus("APPROVED");
        adId = adRepository.save(ad).getId();

        // 同一广告跨两媒体：新闻 2 次曝光 + 0 点击，微光 1 次曝光 + 1 次点击
        impression(2L, "news-banner-1");
        impression(2L, "news-banner-1");
        impression(3L, "feed-card-1");
        click(3L, "feed-card-1");

        settlement(2L, "新闻头条", 2, 0, 3.0);
        settlement(3L, "微光信息流", 1, 1, 5.0);
    }

    private void impression(Long mediaMemberId, String slotId) {
        Impression e = new Impression();
        e.setAdId(adId);
        e.setUid("U001");
        e.setSlotId(slotId);
        e.setMediaMemberId(mediaMemberId);
        e.setRequestId("imp-" + UUID.randomUUID());
        impressionRepository.save(e);
    }

    private void click(Long mediaMemberId, String slotId) {
        Click c = new Click();
        c.setAdId(adId);
        c.setUid("U001");
        c.setSlotId(slotId);
        c.setMediaMemberId(mediaMemberId);
        c.setRequestId("clk-" + UUID.randomUUID());
        clickRepository.save(c);
    }

    private void settlement(Long mediaMemberId, String mediaName, int imp, int clk, double amount) {
        Settlement s = new Settlement();
        s.setAdId(adId);
        s.setMediaMemberId(mediaMemberId);
        s.setMediaName(mediaName);
        s.setImpressions(imp);
        s.setClicks(clk);
        s.setAmount(amount);
        s.setBillingType("CPC");
        settlementRepository.save(s);
    }

    private String token(String username) {
        return authService.login(username, "123456").getToken();
    }

    @Test
    void summaryFiltersByMediaMembership() throws Exception {
        mockMvc.perform(get("/api/report/summary").header("X-Token", token("admin")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.impressions").value(3))
            .andExpect(jsonPath("$.clicks").value(1))
            .andExpect(jsonPath("$.spend").value(8.0))
            .andExpect(jsonPath("$.settlements").value(2));

        mockMvc.perform(get("/api/report/summary").header("X-Token", token("provider")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.impressions").value(2))
            .andExpect(jsonPath("$.clicks").value(0))
            .andExpect(jsonPath("$.spend").value(3.0))
            .andExpect(jsonPath("$.settlements").value(1));

        mockMvc.perform(get("/api/report/summary").header("X-Token", token("provider_feed")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.impressions").value(1))
            .andExpect(jsonPath("$.clicks").value(1))
            .andExpect(jsonPath("$.spend").value(5.0))
            .andExpect(jsonPath("$.settlements").value(1));

        mockMvc.perform(get("/api/report/summary").header("X-Token", token("advertiser")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.impressions").value(3))
            .andExpect(jsonPath("$.clicks").value(1))
            .andExpect(jsonPath("$.spend").value(8.0));
    }

    @Test
    void timeseriesFiltersByMediaMembership() throws Exception {
        mockMvc.perform(get("/api/report/timeseries").param("days", "7")
                .header("X-Token", token("provider")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[6].impressions").value(2))
            .andExpect(jsonPath("$[6].clicks").value(0));

        mockMvc.perform(get("/api/report/timeseries").param("days", "7")
                .header("X-Token", token("provider_feed")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[6].impressions").value(1))
            .andExpect(jsonPath("$[6].clicks").value(1));

        mockMvc.perform(get("/api/report/timeseries").param("days", "7")
                .header("X-Token", token("admin")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[6].impressions").value(3))
            .andExpect(jsonPath("$[6].clicks").value(1));
    }

    @Test
    void settlementsListIsScopedToProvider() throws Exception {
        mockMvc.perform(get("/api/report/settlements").header("X-Token", token("provider")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].mediaMemberId").value(2));

        mockMvc.perform(get("/api/report/settlements").header("X-Token", token("provider_feed")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].mediaMemberId").value(3));

        mockMvc.perform(get("/api/report/settlements").header("X-Token", token("admin")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void slotReportGroupsByMediaAndResolvesSlotName() throws Exception {
        mockMvc.perform(get("/api/report/slots").header("X-Token", token("provider")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].slotId").value("news-banner-1"))
            .andExpect(jsonPath("$[0].slotName").value("首页顶部横幅"))
            .andExpect(jsonPath("$[0].impressions").value(2))
            .andExpect(jsonPath("$[0].clicks").value(0))
            .andExpect(jsonPath("$[0].ctr").value(0.0));

        mockMvc.perform(get("/api/report/slots").header("X-Token", token("provider_feed")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(1))
            .andExpect(jsonPath("$[0].slotId").value("feed-card-1"))
            .andExpect(jsonPath("$[0].slotName").value("信息流原生卡片"))
            .andExpect(jsonPath("$[0].impressions").value(1))
            .andExpect(jsonPath("$[0].clicks").value(1))
            .andExpect(jsonPath("$[0].ctr").value(100.0));

        mockMvc.perform(get("/api/report/slots").header("X-Token", token("admin")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.length()").value(2))
            .andExpect(jsonPath("$[0].slotId").value("news-banner-1"))
            .andExpect(jsonPath("$[1].slotId").value("feed-card-1"));

        mockMvc.perform(get("/api/report/slots").header("X-Token", token("advertiser")))
            .andExpect(status().isForbidden());
    }
}
