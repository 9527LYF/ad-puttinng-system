package com.example.adplatform.repository;

import com.example.adplatform.entity.AdRequestLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AdRequestLogRepository extends JpaRepository<AdRequestLog, Long> {
    List<AdRequestLog> findByUidAndCreatedAtAfter(String uid, LocalDateTime createdAt);

    List<AdRequestLog> findByUid(String uid);

    long countByUid(String uid);

    long countByUidAndSlotId(String uid, String slotId);

    Optional<AdRequestLog> findByServeId(String serveId);
}
