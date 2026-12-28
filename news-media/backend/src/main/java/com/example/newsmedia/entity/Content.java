package com.example.newsmedia.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "content", indexes = @Index(name = "idx_content_published_at", columnList = "published_at"))
public class Content {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String title;
    private String summary;
    private String tags;
    /** 门户字段：正文/封面/作者/来源/发布时间/阅读数（ddl-auto:update 追加列，向后兼容） */
    @Column(length = 8000)
    private String body;
    private String coverUrl;
    private String author;
    private String source;
    private LocalDateTime publishedAt;
    private Integer views;

    public Content() {}

    public Content(String title, String summary, String tags) {
        this.title = title;
        this.summary = summary;
        this.tags = tags;
    }

    public Content(String title, String summary, String tags, String body, String coverUrl,
                   String author, String source, LocalDateTime publishedAt, Integer views) {
        this(title, summary, tags);
        this.body = body;
        this.coverUrl = coverUrl;
        this.author = author;
        this.source = source;
        this.publishedAt = publishedAt;
        this.views = views;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }
    public String getCoverUrl() { return coverUrl; }
    public void setCoverUrl(String coverUrl) { this.coverUrl = coverUrl; }
    public String getAuthor() { return author; }
    public void setAuthor(String author) { this.author = author; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public LocalDateTime getPublishedAt() { return publishedAt; }
    public void setPublishedAt(LocalDateTime publishedAt) { this.publishedAt = publishedAt; }
    public Integer getViews() { return views; }
    public void setViews(Integer views) { this.views = views; }
}
