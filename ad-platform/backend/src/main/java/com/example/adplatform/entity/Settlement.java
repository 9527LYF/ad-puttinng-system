package com.example.adplatform.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "settlement", indexes = {
    @Index(name = "idx_settlement_media_member", columnList = "media_member_id"),
    @Index(name = "idx_settlement_ad_id", columnList = "ad_id")
})
public class Settlement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long adId;
    private Long mediaMemberId;
    private String mediaName;
    private Integer impressions;
    private Integer clicks;
    private Double amount;
    private String billingType;
    private LocalDateTime createdAt = LocalDateTime.now();

    public Settlement() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getAdId() { return adId; }
    public void setAdId(Long adId) { this.adId = adId; }
    public Long getMediaMemberId() { return mediaMemberId; }
    public void setMediaMemberId(Long mediaMemberId) { this.mediaMemberId = mediaMemberId; }
    public String getMediaName() { return mediaName; }
    public void setMediaName(String mediaName) { this.mediaName = mediaName; }
    public Integer getImpressions() { return impressions; }
    public void setImpressions(Integer impressions) { this.impressions = impressions; }
    public Integer getClicks() { return clicks; }
    public void setClicks(Integer clicks) { this.clicks = clicks; }
    public Double getAmount() { return amount; }
    public void setAmount(Double amount) { this.amount = amount; }
    public String getBillingType() { return billingType; }
    public void setBillingType(String billingType) { this.billingType = billingType; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
