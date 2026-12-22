package com.example.adplatform.repository;

import com.example.adplatform.entity.BrowseRequestLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BrowseRequestLogRepository extends JpaRepository<BrowseRequestLog, Long> {
    boolean existsByRequestId(String requestId);
}
