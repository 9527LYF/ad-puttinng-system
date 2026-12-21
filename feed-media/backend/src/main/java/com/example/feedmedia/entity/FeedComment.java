package com.example.feedmedia.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** 真实用户评论记录（信息流动态） */
@Entity
@Table(name = "feed_comment")
public class FeedComment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "content_id", nullable = false)
    private Long contentId;
    @Column(nullable = false)
    private String uid;
    private String username;
    @Column(length = 500, nullable = false)
    private String body;
    private LocalDateTime createdAt = LocalDateTime.now();

    public FeedComment() {}

    public FeedComment(Long contentId, String uid, String username, String body) {
        this.contentId = contentId;
        this.uid = uid;
        this.username = username;
        this.body = body;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getContentId() { return contentId; }
    public void setContentId(Long contentId) { this.contentId = contentId; }
    public String getUid() { return uid; }
    public void setUid(String uid) { this.uid = uid; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
