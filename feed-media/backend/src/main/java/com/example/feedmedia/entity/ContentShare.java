package com.example.feedmedia.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** 真实用户转发记录：同一用户对同一条动态只计一次 */
@Entity
@Table(name = "content_share", uniqueConstraints = @UniqueConstraint(columnNames = {"content_id", "uid"}))
public class ContentShare {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "content_id", nullable = false)
    private Long contentId;
    @Column(nullable = false)
    private String uid;
    private LocalDateTime createdAt = LocalDateTime.now();

    public ContentShare() {}

    public ContentShare(Long contentId, String uid) {
        this.contentId = contentId;
        this.uid = uid;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getContentId() { return contentId; }
    public void setContentId(Long contentId) { this.contentId = contentId; }
    public String getUid() { return uid; }
    public void setUid(String uid) { this.uid = uid; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
