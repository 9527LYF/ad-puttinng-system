package com.example.newsmedia.entity;

import jakarta.persistence.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "slot")
public class AdSlot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String name;
    private String size;
    @Column(name = "platform_slot_id")
    private String platformSlotId;
    /** 第四阶段：广告位启停（旧数据 null 视为启用） */
    private Boolean enabled = true;
    private LocalDateTime updatedAt = LocalDateTime.now();
    /** 第四阶段反馈：真实版位（home-top 首页顶部横幅 / home-right 首页右栏） */
    private String placement;
    /** 4→5：同步平台失败待重试状态 */
    private Boolean syncPending = false;
    @Column(name = "last_sync_error", length = 255)
    private String lastSyncError;

    public AdSlot() {}

    public AdSlot(String name, String size, String platformSlotId) {
        this.name = name;
        this.size = size;
        this.platformSlotId = platformSlotId;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSize() { return size; }
    public void setSize(String size) { this.size = size; }
    public String getPlatformSlotId() { return platformSlotId; }
    public void setPlatformSlotId(String platformSlotId) { this.platformSlotId = platformSlotId; }
    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public String getPlacement() { return placement; }
    public void setPlacement(String placement) { this.placement = placement; }
    public Boolean getSyncPending() { return syncPending; }
    public void setSyncPending(Boolean syncPending) { this.syncPending = syncPending; }
    public String getLastSyncError() { return lastSyncError; }
    public void setLastSyncError(String lastSyncError) { this.lastSyncError = lastSyncError; }
    /** 响应附加字段：当前本地状态是否已成功登记到平台 */
    public Boolean getPlatformSynced() { return !Boolean.TRUE.equals(syncPending); }
}
