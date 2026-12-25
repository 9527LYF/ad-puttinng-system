package com.example.adplatform.repository;

import com.example.adplatform.entity.AdRequestLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AdRequestLogRepository extends JpaRepository<AdRequestLog, Long> {
    List<AdRequestLog> findByUidAndCreatedAtAfter(String uid, LocalDateTime createdAt);

    long countByUid(String uid);

    Optional<AdRequestLog> findByServeId(String serveId);
}
