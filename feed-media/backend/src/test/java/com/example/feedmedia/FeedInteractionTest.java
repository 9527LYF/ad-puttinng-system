package com.example.feedmedia;

import com.example.feedmedia.config.PlatformIdentity;
import com.example.feedmedia.entity.Content;
import com.example.feedmedia.repository.*;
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

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "platform.url=http://127.0.0.1:1")
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Transactional
class FeedInteractionTest {
    @Autowired MockMvc mockMvc;
    @Autowired ContentRepository contentRepository;
    @Autowired ContentLikeRepository likeRepository;
    @Autowired ContentShareRepository shareRepository;
    @Autowired FeedCommentRepository commentRepository;
    @MockBean PlatformIdentity platformIdentity;

    private Long contentId;

    @BeforeEach
    void setUp() {
        Content c = new Content();
        c.setTitle("4C 互动测试");
        c.setSummary("测试摘要");
        c.setTags("测试");
        c.setAuthor("测试作者");
        c.setLikes(0);
        c.setShares(0);
        c.setComments(0);
        contentId = contentRepository.saveAndFlush(c).getId();
        when(platformIdentity.verify(any())).thenAnswer(call -> {
            String token = call.getArgument(0);
            if ("feed-token-1".equals(token)) return Map.of("uid", "feed-tester-1", "username", "tester_one");
            if ("feed-token-2".equals(token)) return Map.of("uid", "feed-tester-2", "username", "tester_two");
            return null;
        });
    }

    @Test
    void likeAndShareToggleWithConsistentCounts() throws Exception {
        // 第一次点赞 +1，再次点击取消回到 0，明细与 content.likes 始终一致
        mockMvc.perform(post("/api/content/{id}/like", contentId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"feed-token-1\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.liked").value(true))
            .andExpect(jsonPath("$.likes").value(1));
        assertThat(likeRepository.existsByContentIdAndUid(contentId, "feed-tester-1")).isTrue();

        mockMvc.perform(post("/api/content/{id}/like", contentId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"feed-token-1\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.liked").value(false))
            .andExpect(jsonPath("$.likes").value(0));
        assertThat(likeRepository.existsByContentIdAndUid(contentId, "feed-tester-1")).isFalse();
        assertThat(contentRepository.findById(contentId).orElseThrow().getLikes()).isZero();

        // 两个不同用户各点一次：计数等于明细条数
        for (String token : new String[]{"feed-token-1", "feed-token-2"}) {
            mockMvc.perform(post("/api/content/{id}/like", contentId).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"token\":\"" + token + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.liked").value(true));
        }
        assertThat(contentRepository.findById(contentId).orElseThrow().getLikes()).isEqualTo(2);

        // 转发同样按用户切换，计数不会负溢
        mockMvc.perform(post("/api/content/{id}/share", contentId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"feed-token-1\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.shared").value(true))
            .andExpect(jsonPath("$.shares").value(1));
        mockMvc.perform(post("/api/content/{id}/share", contentId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"feed-token-1\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.shared").value(false))
            .andExpect(jsonPath("$.shares").value(0));
        assertThat(shareRepository.existsByContentIdAndUid(contentId, "feed-tester-1")).isFalse();
        assertThat(contentRepository.findById(contentId).orElseThrow().getShares()).isZero();

        // 未登录不能互动
        mockMvc.perform(post("/api/content/{id}/like", contentId).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/content/{id}/share", contentId).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized());
        assertThat(contentRepository.findById(contentId).orElseThrow().getLikes()).isEqualTo(2);
    }

    @Test
    void commentsCountAlwaysMatchesDetailRowsAndInvalidCommentsRejected() throws Exception {
        mockMvc.perform(post("/api/content/{id}/comments", contentId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"feed-token-1\",\"body\":\"第一条评论\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.comments").value(1));
        mockMvc.perform(post("/api/content/{id}/comments", contentId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"feed-token-2\",\"body\":\"第二条评论\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.comments").value(2));

        long detailCount = commentRepository.countByContentId(contentId);
        assertThat(detailCount).isEqualTo(2);
        assertThat(contentRepository.findById(contentId).orElseThrow().getComments()).isEqualTo(2);

        // 列表与总数、字段一致，按提交顺序返回
        mockMvc.perform(get("/api/content/{id}/comments", contentId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.total").value(2))
            .andExpect(jsonPath("$.comments.length()").value(2))
            .andExpect(jsonPath("$.comments[0].body").value("第一条评论"))
            .andExpect(jsonPath("$.comments[1].body").value("第二条评论"));

        // 空评论/超长评论 400，不产生明细也不改变计数
        mockMvc.perform(post("/api/content/{id}/comments", contentId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"feed-token-1\",\"body\":\"   \"}"))
            .andExpect(status().isBadRequest());
        String tooLong = "x".repeat(501);
        mockMvc.perform(post("/api/content/{id}/comments", contentId).contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"feed-token-1\",\"body\":\"" + tooLong + "\"}"))
            .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/content/{id}/comments", contentId).contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized());

        assertThat(commentRepository.countByContentId(contentId)).isEqualTo(detailCount);
        assertThat(contentRepository.findById(contentId).orElseThrow().getComments()).isEqualTo(2);
    }
}
