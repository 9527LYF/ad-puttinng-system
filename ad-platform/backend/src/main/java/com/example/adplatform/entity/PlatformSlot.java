package com.example.adplatform.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** 平台登记的广告位（归属媒体会员；由媒体后端经 HMAC 签名接口同步） */
@Entity
@Table(name = "platform_slot",
    uniqueConstraints = @UniqueConstraint(columnNames = "slot_key"),
    indexes = @Index(name = "idx_platform_slot_media_member", columnList = "media_member_id"))
public class PlatformSlot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "slot_key", nullable = false)
    private String slotKey;
    @Column(name = "media_member_id", nullable = false)
    private Long mediaMemberId;
    private String name;
    private String size;
    /** 媒体页面上真实存在的展示版位，如 home-top / home-right / feed-inline */
    private String placement;
    private Boolean enabled = true;
    private LocalDateTime updatedAt = LocalDateTime.now();

    public PlatformSlot() {}

    public PlatformSlot(String slotKey, Long mediaMemberId, String name, String size, Boolean enabled) {
        this.slotKey = slotKey;
        this.mediaMemberId = mediaMemberId;
        this.name = name;
        this.size = size;
        this.enabled = enabled == null ? Boolean.TRUE : enabled;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getSlotKey() { return slotKey; }
    public void setSlotKey(String slotKey) { this.slotKey = slotKey; }
    public Long getMediaMemberId() { return mediaMemberId; }
    public void setMediaMemberId(Long mediaMemberId) { this.mediaMemberId = mediaMemberId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getSize() { return size; }
    public void setSize(String size) { this.size = size; }
    public String getPlacement() { return placement; }
    public void setPlacement(String placement) { this.placement = placement; }
    public Boolean getEnabled() { return enabled; }
    public void setEnabled(Boolean enabled) { this.enabled = enabled; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
