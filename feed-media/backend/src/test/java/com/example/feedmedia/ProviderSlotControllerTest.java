package com.example.feedmedia;

import com.example.feedmedia.config.ProviderAuth;
import com.example.feedmedia.config.SlotPlatformSync;
import com.example.feedmedia.entity.AdSlot;
import com.example.feedmedia.repository.AdSlotRepository;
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
            .thenReturn(new ProviderAuth.Result(ProviderAuth.Status.OK, "provider_feed", null));
    }

    @Test
    void createDerivesSpecFromFeedPlacementAndIgnoresClientSize() throws Exception {
        mockMvc.perform(post("/api/provider/slots").header("X-Token", TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"发现页测试位\",\"placement\":\"feed-spot\",\"size\":\"999x999\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("发现页测试位"))
            .andExpect(jsonPath("$.placement").value("feed-spot"))
            .andExpect(jsonPath("$.size").value("小卡片·缩略图约64×64"));

        AdSlot created = slotRepository.findAll().stream()
            .filter(s -> "发现页测试位".equals(s.getName()))
            .findFirst().orElseThrow();
        assertThat(created.getPlacement()).isEqualTo("feed-spot");
        assertThat(created.getSize()).isEqualTo("小卡片·缩略图约64×64");
        verify(slotPlatformSync, atLeastOnce()).sync(any(AdSlot.class));
    }

    @Test
    void updateDerivesSpecWhenPlacementChanges() throws Exception {
        AdSlot slot = new AdSlot("可编辑信息流位", "feed-native", "feed-slot-test01");
        slot.setPlacement("feed-inline");
        slot = slotRepository.saveAndFlush(slot);

        mockMvc.perform(put("/api/provider/slots/{id}", slot.getId()).header("X-Token", TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"改为发现页小卡\",\"placement\":\"feed-spot\",\"enabled\":false}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("改为发现页小卡"))
            .andExpect(jsonPath("$.placement").value("feed-spot"))
            .andExpect(jsonPath("$.size").value("小卡片·缩略图约64×64"))
            .andExpect(jsonPath("$.enabled").value(false));
    }
}
