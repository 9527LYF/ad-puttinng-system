package com.example.ecommerce.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "ad")
public class Ad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String title;
    @Column(length = 2048)
    private String creativeUrl;
    private Double budget;
    private String billingType;
    private Double bidPrice;
    private String targetTags;
    private String status;
    private String rejectReason;
    @Column(name = "platform_ad_id")
    private Long platformAdId;
    private Integer syncAttempts = 0;
    private LocalDateTime lastSyncAttemptAt;

    public Ad() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getCreativeUrl() { return creativeUrl; }
    public void setCreativeUrl(String creativeUrl) { this.creativeUrl = creativeUrl; }
    public Double getBudget() { return budget; }
    public void setBudget(Double budget) { this.budget = budget; }
    public String getBillingType() { return billingType; }
    public void setBillingType(String billingType) { this.billingType = billingType; }
    public Double getBidPrice() { return bidPrice; }
    public void setBidPrice(Double bidPrice) { this.bidPrice = bidPrice; }
    public String getTargetTags() { return targetTags; }
    public void setTargetTags(String targetTags) { this.targetTags = targetTags; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getRejectReason() { return rejectReason; }
    public void setRejectReason(String rejectReason) { this.rejectReason = rejectReason; }
    public Long getPlatformAdId() { return platformAdId; }
    public void setPlatformAdId(Long platformAdId) { this.platformAdId = platformAdId; }
    public Integer getSyncAttempts() { return syncAttempts; }
    public void setSyncAttempts(Integer syncAttempts) { this.syncAttempts = syncAttempts; }
    public LocalDateTime getLastSyncAttemptAt() { return lastSyncAttemptAt; }
    public void setLastSyncAttemptAt(LocalDateTime lastSyncAttemptAt) { this.lastSyncAttemptAt = lastSyncAttemptAt; }
}
