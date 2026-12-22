package com.example.adplatform.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * 浏览行为幂等记录：requestId 唯一，同一请求重复到达时不再累加兴趣权重。
 */
@Entity
@Table(name = "browse_request_log",
    uniqueConstraints = @UniqueConstraint(name = "uk_browse_request_id", columnNames = "request_id"))
public class BrowseRequestLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "request_id", nullable = false, length = 128)
    private String requestId;
    private String platformUid;
    private LocalDateTime createdAt = LocalDateTime.now();

    public BrowseRequestLog() {}

    public BrowseRequestLog(String requestId, String platformUid) {
        this.requestId = requestId;
        this.platformUid = platformUid;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getRequestId() { return requestId; }
    public void setRequestId(String requestId) { this.requestId = requestId; }
    public String getPlatformUid() { return platformUid; }
    public void setPlatformUid(String platformUid) { this.platformUid = platformUid; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
