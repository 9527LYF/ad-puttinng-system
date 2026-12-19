package com.example.adplatform.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "impression", uniqueConstraints = @UniqueConstraint(columnNames = "request_id"))
public class Impression {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long adId;
    private String uid;
    private String slotId;
    /** 第三轮：事件归属的媒体会员（由 X-Api-Key 解析；旧数据为 null） */
    private Long mediaMemberId;
    @Column(name = "request_id")
    private String requestId;
    private LocalDateTime createdAt = LocalDateTime.now();

    public Impression() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getAdId() { return adId; }
    public void setAdId(Long adId) { this.adId = adId; }
    public String getUid() { return uid; }
    public void setUid(String uid) { this.uid = uid; }
    public String getSlotId() { return slotId; }
    public void setSlotId(String slotId) { this.slotId = slotId; }
    public Long getMediaMemberId() { return mediaMemberId; }
    public void setMediaMemberId(Long mediaMemberId) { this.mediaMemberId = mediaMemberId; }
    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
