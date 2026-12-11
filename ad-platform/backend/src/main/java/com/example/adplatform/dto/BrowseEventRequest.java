package com.example.adplatform.dto;

import java.util.List;

public class BrowseEventRequest {
    private String platformUid;
    private Long productId;
    private String category;
    private List<String> tags;
    private Long timestamp;

    public BrowseEventRequest() {}

    public String getPlatformUid() { return platformUid; }
    public void setPlatformUid(String platformUid) { this.platformUid = platformUid; }
    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags; }
    public Long getTimestamp() { return timestamp; }
    public void setTimestamp(Long timestamp) { this.timestamp = timestamp; }
}
