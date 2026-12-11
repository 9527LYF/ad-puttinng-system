package com.example.adplatform.dto;

public class AdResponse {
    private Long adId;
    private String title;
    private String creativeUrl;
    private String billingType;
    private String matchReason;

    public AdResponse() {}

    public AdResponse(Long adId, String title, String creativeUrl, String billingType, String matchReason) {
        this.adId = adId;
        this.title = title;
        this.creativeUrl = creativeUrl;
        this.billingType = billingType;
        this.matchReason = matchReason;
    }

    public Long getAdId() { return adId; }
    public void setAdId(Long adId) { this.adId = adId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getCreativeUrl() { return creativeUrl; }
    public void setCreativeUrl(String creativeUrl) { this.creativeUrl = creativeUrl; }
    public String getBillingType() { return billingType; }
    public void setBillingType(String billingType) { this.billingType = billingType; }
    public String getMatchReason() { return matchReason; }
    public void setMatchReason(String matchReason) { this.matchReason = matchReason; }
}
