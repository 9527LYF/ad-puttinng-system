package com.example.adplatform.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/** 每个广告在每个媒体的累计曝光进度，避免每次曝光都对全量 impression 做 COUNT。 */
@Entity
@Table(name = "cpm_progress",
    uniqueConstraints = @UniqueConstraint(name = "uk_cpm_progress_ad_media", columnNames = {"ad_id", "media_member_id"}))
public class CpmProgress {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "ad_id", nullable = false)
    private Long adId;

    @Column(name = "media_member_id", nullable = false)
    private Long mediaMemberId;

    @Column(name = "impression_count", nullable = false)
    private long impressionCount;

    public CpmProgress() {}

    public CpmProgress(Long adId, Long mediaMemberId, long impressionCount) {
        this.adId = adId;
        this.mediaMemberId = mediaMemberId;
        this.impressionCount = impressionCount;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getAdId() { return adId; }
    public void setAdId(Long adId) { this.adId = adId; }
    public Long getMediaMemberId() { return mediaMemberId; }
    public void setMediaMemberId(Long mediaMemberId) { this.mediaMemberId = mediaMemberId; }
    public long getImpressionCount() { return impressionCount; }
    public void setImpressionCount(long impressionCount) { this.impressionCount = impressionCount; }
}
