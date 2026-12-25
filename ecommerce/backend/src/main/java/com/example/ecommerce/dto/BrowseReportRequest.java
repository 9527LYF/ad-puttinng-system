package com.example.ecommerce.dto;

import java.util.List;

public class BrowseReportRequest {
    private String platformUid;
    private Long productId;
    private String category;
    private List<String> tags;
    private Long timestamp;
    /** 4C：电商生成 shop-browse-<eventId>，平台按此幂等去重 */
    private String requestId;
    /** 登录用户 token（放请求体，不拼 URL） */
    private String token;

    public BrowseReportRequest() {}

    public String getPlatformUid() { return platformUid; }
    public void setPlatformUid(String platformUid) { this.platformUid = platformUid; }
    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public List<String> tags() { return tags; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags; }
    public Long getTimestamp() { return timestamp; }
    public void setTimestamp(Long timestamp) { this.timestamp = timestamp; }
    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
}
