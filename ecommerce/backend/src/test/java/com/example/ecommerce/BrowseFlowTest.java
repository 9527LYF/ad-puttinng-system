package com.example.ecommerce;

import com.example.ecommerce.entity.BrowseEvent;
import com.example.ecommerce.repository.BrowseEventRepository;
import com.example.ecommerce.service.BrowseService;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 浏览上报与补报的回归测试：
 * 1) /api/browse 必须登录，uid 只取 token 解析结果（忽略请求体 uid）；
 * 2) 达到重试上限的历史失败事件不得再占满扫描窗口，阻塞新的待补报事件。
 */
@SpringBootTest(properties = "browse.sync.retry-ms=86400000")
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
class BrowseFlowTest {
    private static final HttpServer PLATFORM_STUB;

    static {
        try {
            PLATFORM_STUB = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            PLATFORM_STUB.createContext("/api/identity/me", exchange -> {
                String token = exchange.getRequestHeaders().getFirst("X-Token");
                int status = 200;
                String json;
                if ("alice-token".equals(token)) {
                    json = "{\"ok\":true,\"uid\":\"U900\",\"username\":\"alice\"}";
                } else {
                    status = 401;
                    json = "{\"ok\":false,\"error\":\"无效身份\"}";
                }
                writeJson(exchange, status, json);
            });
            PLATFORM_STUB.createContext("/api/events/browse", exchange -> {
                exchange.getRequestBody().readAllBytes();
                writeJson(exchange, 200, "{\"ok\":true,\"duplicate\":false}");
            });
            PLATFORM_STUB.start();
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static void writeJson(com.sun.net.httpserver.HttpExchange exchange, int status, String json)
        throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) { os.write(bytes); }
    }

    @DynamicPropertySource
    static void platformUrl(DynamicPropertyRegistry registry) {
        registry.add("platform.url", () -> "http://127.0.0.1:" + PLATFORM_STUB.getAddress().getPort());
    }

    @AfterAll
    static void stopStub() {
        PLATFORM_STUB.stop(0);
    }

    @Autowired MockMvc mockMvc;
    @Autowired BrowseEventRepository browseEventRepository;
    @Autowired BrowseService browseService;

    @Test
    void browseRequiresLoginAndUsesTokenUidOnly() throws Exception {
        // 无 token：401，不落库
        mockMvc.perform(post("/api/browse").contentType(MediaType.APPLICATION_JSON)
                .content("{\"uid\":\"U999\",\"productId\":1}"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.error").value("请先登录"));

        // 无效 token：401
        mockMvc.perform(post("/api/browse").header("X-Token", "bad-token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"uid\":\"U999\",\"productId\":1}"))
            .andExpect(status().isUnauthorized());

        // 有效 token：即使请求体伪造 uid，也按 token 解析出的 uid 入账
        mockMvc.perform(post("/api/browse").header("X-Token", "alice-token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"uid\":\"U999\",\"productId\":1}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.ok").value(true))
            .andExpect(jsonPath("$.synced").value(true));

        List<BrowseEvent> events = browseEventRepository.findByPlatformUidOrderByCreatedAtDesc("U900");
        assertThat(events).isNotEmpty();
        assertThat(events.get(0).getPlatformUid()).isEqualTo("U900");
        assertThat(events.get(0).getSynced()).isTrue();
        assertThat(browseEventRepository.findByPlatformUidOrderByCreatedAtDesc("U999")).isEmpty();
    }

    @Test
    void exhaustedEventsDoNotBlockNewRetryableOnes() {
        List<BrowseEvent> exhausted = new ArrayList<>();
        for (int i = 0; i < 120; i++) {
            BrowseEvent e = new BrowseEvent();
            e.setPlatformUid("U-exhausted-" + i);
            e.setProductId(1L);
            e.setCategory("数码");
            e.setTags("手机");
            e.setSynced(false);
            e.setSyncAttempts(10); // 等于默认上限，补报应跳过
            exhausted.add(e);
        }
        browseEventRepository.saveAllAndFlush(exhausted);

        BrowseEvent fresh = new BrowseEvent();
        fresh.setPlatformUid("U-fresh");
        fresh.setProductId(1L);
        fresh.setCategory("数码");
        fresh.setTags("手机");
        fresh.setSynced(false);
        fresh.setSyncAttempts(1);
        fresh = browseEventRepository.saveAndFlush(fresh);

        int synced = browseService.retryUnsynced();
        assertThat(synced).isGreaterThanOrEqualTo(1);
        assertThat(browseEventRepository.findById(fresh.getId()).orElseThrow().getSynced()).isTrue();
        // 已耗尽的事件仍保留为未同步、次数不再增加
        BrowseEvent stillExhausted = browseEventRepository.findById(exhausted.get(0).getId()).orElseThrow();
        assertThat(stillExhausted.getSynced()).isFalse();
        assertThat(stillExhausted.getSyncAttempts()).isEqualTo(10);
    }
}
