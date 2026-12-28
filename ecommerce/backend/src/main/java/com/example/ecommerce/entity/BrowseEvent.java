package com.example.ecommerce.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "browse_event", indexes = {
    @Index(name = "idx_browse_event_synced", columnList = "synced"),
    @Index(name = "idx_browse_event_platform_uid", columnList = "platform_uid"),
    @Index(name = "idx_browse_event_retry", columnList = "synced, sync_attempts, id")
})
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
    /** 4C：向平台上报的尝试次数（首次上报也计一次），旧数据为 null 时按 0 处理 */
    private Integer syncAttempts = 0;
    /** 4C：最近一次上报尝试时间 */
    private LocalDateTime lastSyncAttemptAt;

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
    public Integer getSyncAttempts() { return syncAttempts; }
    public void setSyncAttempts(Integer syncAttempts) { this.syncAttempts = syncAttempts; }
    public LocalDateTime getLastSyncAttemptAt() { return lastSyncAttemptAt; }
    public void setLastSyncAttemptAt(LocalDateTime lastSyncAttemptAt) { this.lastSyncAttemptAt = lastSyncAttemptAt; }
}
