package com.example.ecommerce;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import com.example.ecommerce.repository.ProductRepository;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * 电商商品写接口验收：本地 HttpServer 模拟平台 /api/auth/me，
 * 不依赖真实平台服务；商家 token 走完成功 CRUD，非商家有效身份 403，无效 token 401。
 */
@SpringBootTest(properties = "browse.sync.retry-ms=86400000")
@AutoConfigureMockMvc
@ActiveProfiles("dev")
class ProductManagementTest {
    private static final HttpServer AUTH_STUB;

    static {
        try {
            AUTH_STUB = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            AUTH_STUB.createContext("/api/auth/me", exchange -> {
                String token = exchange.getRequestHeaders().getFirst("X-Token");
                int status = 200;
                String json;
                if ("merchant-token".equals(token)) {
                    json = "{\"ok\":true,\"role\":\"ADVERTISER\",\"memberId\":1,\"username\":\"merchant\"}";
                } else if ("admin-token".equals(token)) {
                    json = "{\"ok\":true,\"role\":\"ADMIN\",\"memberId\":\"\",\"username\":\"admin\"}";
                } else if ("provider-token".equals(token)) {
                    json = "{\"ok\":true,\"role\":\"SLOT_PROVIDER\",\"memberId\":2,\"username\":\"provider\"}";
                } else if ("consumer-token".equals(token)) {
                    json = "{\"ok\":true,\"role\":\"CONSUMER\",\"username\":\"consumer\"}";
                } else {
                    status = 401;
                    json = "{\"error\":\"请先登录\"}";
                }
                byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
                exchange.sendResponseHeaders(status, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) { os.write(bytes); }
            });
            AUTH_STUB.start();
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    @DynamicPropertySource
    static void platformUrl(DynamicPropertyRegistry registry) {
        registry.add("platform.url", () -> "http://127.0.0.1:" + AUTH_STUB.getAddress().getPort());
    }

    @AfterAll
    static void stopStub() {
        AUTH_STUB.stop(0);
    }

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired ProductRepository productRepository;
    private final List<Long> created = new ArrayList<>();
    private final List<Path> uploadedFiles = new ArrayList<>();

    @AfterEach
    void cleanup() {
        for (Long id : created) productRepository.deleteById(id);
        for (Path path : uploadedFiles) {
            try { Files.deleteIfExists(path); } catch (IOException ignored) {}
        }
    }

    private long createProduct(String name, String price) throws Exception {
        String body = "{\"name\":\"" + name + "\",\"category\":\"测试分类\",\"price\":" + price + ",\"tags\":\"测试\"}";
        String json = mockMvc.perform(post("/api/products").header("X-Token", "merchant-token")
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value(name))
            .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        long id = objectMapper.readTree(json).get("id").asLong();
        created.add(id);
        return id;
    }

    @Test
    void merchantCanCreateReadUpdateDeleteProduct() throws Exception {
        long id = createProduct("4C测试商品", "19.9");
        mockMvc.perform(get("/api/products/{id}", id))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("4C测试商品"))
            .andExpect(jsonPath("$.price").value(19.9));

        mockMvc.perform(put("/api/products/{id}", id).header("X-Token", "merchant-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"4C测试商品-改\",\"category\":\"测试分类\",\"price\":21.5}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("4C测试商品-改"))
            .andExpect(jsonPath("$.price").value(21.5));
        mockMvc.perform(get("/api/products/{id}", id))
            .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("4C测试商品-改"));

        mockMvc.perform(delete("/api/products/{id}", id).header("X-Token", "merchant-token"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.ok").value(true));
        assertThat(productRepository.existsById(id)).isFalse();
        created.remove(id);
    }

    @Test
    void writesRejectMissingInvalidAndNonMerchantTokensAndInvalidBodies() throws Exception {
        long id = createProduct("4C权限测试商品", "10");

        // 无 token / 无效 token -> 401
        mockMvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"x\",\"category\":\"测试\",\"price\":1}"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/products/{id}", id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"x\",\"category\":\"测试\",\"price\":1}"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/products/{id}", id).header("X-Token", "invalid-token"))
            .andExpect(status().isUnauthorized());
        assertThat(productRepository.existsById(id)).isTrue();

        // 有效平台身份但非商家 -> 403，商品保持不变
        mockMvc.perform(put("/api/products/{id}", id).header("X-Token", "provider-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"越权修改\",\"category\":\"测试\",\"price\":1}"))
            .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/products/{id}", id).header("X-Token", "consumer-token"))
            .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/products").header("X-Token", "provider-token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"越权创建\",\"category\":\"测试\",\"price\":1}"))
            .andExpect(status().isForbidden());
        assertThat(productRepository.findById(id).orElseThrow().getName()).isEqualTo("4C权限测试商品");

        // 商家写接口的 400 参数校验：缺名称、负价格；不改变已有商品
        mockMvc.perform(post("/api/products").header("X-Token", "merchant-token")
                .contentType(MediaType.APPLICATION_JSON).content("{\"category\":\"测试\",\"price\":1}"))
            .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/products/{id}", id).header("X-Token", "merchant-token")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"4C权限测试商品\",\"category\":\"测试\",\"price\":-1}"))
            .andExpect(status().isBadRequest());
        assertThat(productRepository.findById(id).orElseThrow().getPrice()).isEqualTo(10.0);
    }

    @Test
    void adminCanUploadCreativeButNonUploaderRolesAreForbidden() throws Exception {
        byte[] image = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        MockMultipartFile adminFile = new MockMultipartFile("file", "admin-test.png", "image/png", image);
        String response = mockMvc.perform(multipart("/api/ads/upload").file(adminFile)
                .header("X-Token", "admin-token"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.url").isNotEmpty())
            .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String url = objectMapper.readTree(response).get("url").asText();
        uploadedFiles.add(Paths.get("uploads").toAbsolutePath().normalize().resolve(Paths.get(url).getFileName().toString()));

        MockMultipartFile providerFile = new MockMultipartFile("file", "provider-test.png", "image/png", image);
        mockMvc.perform(multipart("/api/ads/upload").file(providerFile)
                .header("X-Token", "provider-token"))
            .andExpect(status().isForbidden());

        MockMultipartFile anonymousFile = new MockMultipartFile("file", "anon-test.png", "image/png", image);
        mockMvc.perform(multipart("/api/ads/upload").file(anonymousFile))
            .andExpect(status().isUnauthorized());
    }
}
