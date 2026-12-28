package com.example.adplatform.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "ad",
    uniqueConstraints = @UniqueConstraint(name = "uk_ad_member_external", columnNames = {"member_id", "external_id"}),
    indexes = @Index(name = "idx_ad_status_member", columnList = "status, member_id"))
public class Ad {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long memberId;
    private String title;
    @Column(length = 2048)
    private String creativeUrl;
    private Double budget;
    private String billingType;
    private Double bidPrice;
    private String targetTags;
    private String status;
    private String rejectReason;
    private String externalId;
    @Version
    private Long version;

    public Ad() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getMemberId() { return memberId; }
    public void setMemberId(Long memberId) { this.memberId = memberId; }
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
    public String getExternalId() { return externalId; }
    public void setExternalId(String externalId) { this.externalId = externalId; }
    public Long getVersion() { return version; }
    public void setVersion(Long version) { this.version = version; }
}
