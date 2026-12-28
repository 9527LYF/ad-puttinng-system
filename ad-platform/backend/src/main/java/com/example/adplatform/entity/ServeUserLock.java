package com.example.adplatform.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

/** 按消费者串行化广告分发事务，防止并发请求绕过频控和轮播计数。 */
@Entity
@Table(name = "serve_user_lock")
public class ServeUserLock {
    @Id
    @Column(length = 255, nullable = false)
    private String uid;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now();

    public ServeUserLock() {}

    public String getUid() { return uid; }
    public void setUid(String uid) { this.uid = uid; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
