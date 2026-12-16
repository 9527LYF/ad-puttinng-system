package com.example.adplatform.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** 兴趣标签人工变更审计日志：谁、何时、给哪个用户、改了什么标签与权重。 */
@Entity
@Table(name = "interest_audit")
public class InterestAudit {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "platform_uid")
    private String platformUid;
    private String tag;
    private Double oldWeight;
    private Double newWeight;
    private String action;      // ADD / UPDATE
    private String operator;    // 操作管理员账号
    private String reason;      // 变更理由（可选）
    private LocalDateTime createdAt = LocalDateTime.now();

    public InterestAudit() {}

    public InterestAudit(String platformUid, String tag, Double oldWeight, Double newWeight,
                         String action, String operator, String reason) {
        this.platformUid = platformUid;
        this.tag = tag;
        this.oldWeight = oldWeight;
        this.newWeight = newWeight;
        this.action = action;
        this.operator = operator;
        this.reason = reason;
    }

    public Long getId() { return id; }
    public String getPlatformUid() { return platformUid; }
    public String getTag() { return tag; }
    public Double getOldWeight() { return oldWeight; }
    public Double getNewWeight() { return newWeight; }
    public String getAction() { return action; }
    public String getOperator() { return operator; }
    public String getReason() { return reason; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
