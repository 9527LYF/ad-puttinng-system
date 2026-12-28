package com.example.adplatform.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "user_interest",
    uniqueConstraints = @UniqueConstraint(columnNames = {"platform_uid", "tag"}),
    indexes = @Index(name = "idx_user_interest_platform_uid", columnList = "platform_uid"))
public class UserInterest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "platform_uid")
    private String platformUid;
    private String tag;
    private Double weight = 0.0;
    private LocalDateTime updatedAt = LocalDateTime.now();
    // 标签来源：AUTO=行为自动采集，MANUAL=管理员人工校准。旧数据为 null 时按 AUTO 处理。
    @Column(name = "source")
    private String source = "AUTO";

    public UserInterest() {}

    public UserInterest(String platformUid, String tag, Double weight) {
        this.platformUid = platformUid;
        this.tag = tag;
        this.weight = weight;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getPlatformUid() { return platformUid; }
    public void setPlatformUid(String platformUid) { this.platformUid = platformUid; }
    public String getTag() { return tag; }
    public void setTag(String tag) { this.tag = tag; }
    public Double getWeight() { return weight; }
    public void setWeight(Double weight) { this.weight = weight; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public String getSource() { return source == null ? "AUTO" : source; }
    public void setSource(String source) { this.source = source; }
}
