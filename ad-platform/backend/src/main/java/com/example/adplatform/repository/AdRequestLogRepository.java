package com.example.adplatform.repository;

import com.example.adplatform.entity.AdRequestLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface AdRequestLogRepository extends JpaRepository<AdRequestLog, Long> {
    List<AdRequestLog> findByUidAndCreatedAtAfter(String uid, LocalDateTime createdAt);

    long countByUid(String uid);
}
