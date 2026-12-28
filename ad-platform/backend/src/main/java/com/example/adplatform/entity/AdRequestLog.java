package com.example.adplatform.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "ad_request_log",
    uniqueConstraints = @UniqueConstraint(name = "uk_ad_request_serve_id", columnNames = "serve_id"),
    indexes = {
        @Index(name = "idx_ad_request_uid_created", columnList = "uid, created_at"),
        @Index(name = "idx_ad_request_uid_slot", columnList = "uid, slot_id"),
        @Index(name = "idx_ad_request_uid_fallback_created", columnList = "uid, fallback, created_at")
    })
public class AdRequestLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String uid;
    private String slotId;
    private Long adId;
    @Column(name = "serve_id")
    private String serveId;
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean fallback = false;
    private LocalDateTime createdAt = LocalDateTime.now();

    public AdRequestLog() {}

    public AdRequestLog(String uid, String slotId, Long adId) {
        this.uid = uid;
        this.slotId = slotId;
        this.adId = adId;
    }

    public AdRequestLog(String uid, String slotId, Long adId, String serveId) {
        this(uid, slotId, adId, serveId, false);
    }

    public AdRequestLog(String uid, String slotId, Long adId, String serveId, boolean fallback) {
        this.uid = uid;
        this.slotId = slotId;
        this.adId = adId;
        this.serveId = serveId;
        this.fallback = fallback;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getUid() { return uid; }
    public void setUid(String uid) { this.uid = uid; }
    public String getSlotId() { return slotId; }
    public void setSlotId(String slotId) { this.slotId = slotId; }
    public Long getAdId() { return adId; }
    public void setAdId(Long adId) { this.adId = adId; }
    public String getServeId() { return serveId; }
    public void setServeId(String serveId) { this.serveId = serveId; }
    public boolean isFallback() { return fallback; }
    public void setFallback(boolean fallback) { this.fallback = fallback; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
