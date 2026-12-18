package com.example.feedmedia.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "content")
public class Content {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String title;
    private String summary;
    private String tags;
    /** 结构化字段：作者/头像/封面/互动数/时间（ddl-auto:update 追加列，向后兼容） */
    private String author;
    private String avatar;
    private String coverUrl;
    private Integer likes;
    private Integer comments;
    private LocalDateTime publishedAt;

    public Content() {}

    public Content(String title, String summary, String tags) {
        this.title = title;
        this.summary = summary;
        this.tags = tags;
    }

    public Content(String title, String summary, String tags, String author, String avatar,
                   String coverUrl, Integer likes, Integer comments, LocalDateTime publishedAt) {
        this(title, summary, tags);
        this.author = author;
        this.avatar = avatar;
        this.coverUrl = coverUrl;
        this.likes = likes;
        this.comments = comments;
        this.publishedAt = publishedAt;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }
    public String getAvatar() { return avatar; }
    public void setAvatar(String avatar) { this.avatar = avatar; }
    public String getCoverUrl() { return coverUrl; }
    public void setCoverUrl(String coverUrl) { this.coverUrl = coverUrl; }
    public Integer getLikes() { return likes; }
    public void setLikes(Integer likes) { this.likes = likes; }
    public Integer getComments() { return comments; }
    public void setComments(Integer comments) { this.comments = comments; }
    public LocalDateTime getPublishedAt() { return publishedAt; }
    public void setPublishedAt(LocalDateTime publishedAt) { this.publishedAt = publishedAt; }
}
