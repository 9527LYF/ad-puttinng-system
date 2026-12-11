package com.example.ecommerce.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "browse_event")
public class BrowseEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String platformUid;
    private Long productId;
    private String category;
    private String tags;
    private LocalDateTime createdAt = LocalDateTime.now();
    private Boolean synced = false;

    public BrowseEvent() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getPlatformUid() { return platformUid; }
    public void setPlatformUid(String platformUid) { this.platformUid = platformUid; }
    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public Boolean getSynced() { return synced; }
    public void setSynced(Boolean synced) { this.synced = synced; }
}
