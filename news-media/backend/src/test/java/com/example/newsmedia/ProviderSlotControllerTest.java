package com.example.newsmedia;

import com.example.newsmedia.config.ProviderAuth;
import com.example.newsmedia.config.SlotPlatformSync;
import com.example.newsmedia.entity.AdSlot;
import com.example.newsmedia.repository.AdSlotRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "platform.url=http://127.0.0.1:1")
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
class ProviderSlotControllerTest {
    private static final String TOKEN = "provider-test-token";

    @Autowired MockMvc mockMvc;
    @Autowired AdSlotRepository slotRepository;
    @MockBean ProviderAuth providerAuth;
    @MockBean SlotPlatformSync slotPlatformSync;

    @BeforeEach
    void setUp() {
        when(providerAuth.authorize(TOKEN))
            .thenReturn(new ProviderAuth.Result(ProviderAuth.Status.OK, "provider", null));
    }

    @Test
    void createDerivesSpecFromPlacementAndIgnoresClientSize() throws Exception {
        mockMvc.perform(post("/api/provider/slots").header("X-Token", TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"右栏测试位\",\"placement\":\"home-right\",\"size\":\"999x999\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("右栏测试位"))
            .andExpect(jsonPath("$.placement").value("home-right"))
            .andExpect(jsonPath("$.size").value("右栏卡片·缩略图约76×76"));

        AdSlot created = slotRepository.findAll().stream()
            .filter(s -> "右栏测试位".equals(s.getName()))
            .findFirst().orElseThrow();
        assertThat(created.getPlacement()).isEqualTo("home-right");
        assertThat(created.getSize()).isEqualTo("右栏卡片·缩略图约76×76");
        verify(slotPlatformSync, atLeastOnce()).sync(any(AdSlot.class));
    }

    @Test
    void updateDerivesSpecAndToggleDoesNotRequireSize() throws Exception {
        AdSlot slot = new AdSlot("可编辑广告位", "old-size", "news-slot-test01");
        slot.setPlacement("home-right");
        slot = slotRepository.saveAndFlush(slot);

        mockMvc.perform(put("/api/provider/slots/{id}", slot.getId()).header("X-Token", TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"改名后的广告位\",\"placement\":\"home-top\",\"enabled\":false,\"size\":\"bad\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("改名后的广告位"))
            .andExpect(jsonPath("$.placement").value("home-top"))
            .andExpect(jsonPath("$.size").value("顶部卡片·封面约190×104"))
            .andExpect(jsonPath("$.enabled").value(false));

        mockMvc.perform(put("/api/provider/slots/{id}", slot.getId()).header("X-Token", TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"改名后的广告位\",\"placement\":\"home-top\",\"enabled\":true}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.size").value("顶部卡片·封面约190×104"))
            .andExpect(jsonPath("$.enabled").value(true));
    }

    @Test
    void invalidPlacementAndMissingNameAreRejected() throws Exception {
        mockMvc.perform(post("/api/provider/slots").header("X-Token", TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"错误版位\",\"placement\":\"nowhere\"}"))
            .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/provider/slots").header("X-Token", TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"placement\":\"home-top\"}"))
            .andExpect(status().isBadRequest());
    }
}
