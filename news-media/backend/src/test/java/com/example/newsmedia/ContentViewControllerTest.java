package com.example.newsmedia;

import com.example.newsmedia.config.PlatformIdentity;
import com.example.newsmedia.entity.Content;
import com.example.newsmedia.repository.ContentRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "platform.url=http://127.0.0.1:1")
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
class ContentViewControllerTest {
    @Autowired MockMvc mockMvc;
    @Autowired ContentRepository contentRepository;
    @MockBean PlatformIdentity platformIdentity;

    private Long newContent() {
        Content c = new Content();
        c.setTitle("4C 阅读计数测试");
        c.setSummary("测试摘要");
        c.setTags("测试");
        c.setBody("测试正文");
        c.setAuthor("测试作者");
        c.setSource("测试来源");
        c.setViews(0);
        return contentRepository.saveAndFlush(c).getId();
    }

    @Test
    void viewRequiresLoginAndIncrementsViewsEachTime() throws Exception {
        when(platformIdentity.verify(any())).thenAnswer(call -> {
            String token = call.getArgument(0);
            return "valid-view-token".equals(token)
                ? Map.of("uid", "view-tester-4c", "username", "view_tester") : null;
        });
        Long id = newContent();

        mockMvc.perform(post("/api/content/{id}/view", id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"valid-view-token\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.views").value(1));
        mockMvc.perform(post("/api/content/{id}/view", id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"valid-view-token\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.views").value(2));

        // 无 token / 无效 token：401 且不增加
        mockMvc.perform(post("/api/content/{id}/view", id).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/content/{id}/view", id).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"invalid-token\"}"))
            .andExpect(status().isUnauthorized());
        assertThat(contentRepository.findById(id).orElseThrow().getViews()).isEqualTo(2);

        mockMvc.perform(post("/api/content/{id}/view", 9999999L).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"valid-view-token\"}"))
            .andExpect(status().isNotFound());
    }
}
