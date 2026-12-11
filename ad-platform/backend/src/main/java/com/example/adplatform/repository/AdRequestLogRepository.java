package com.example.adplatform.repository;

import com.example.adplatform.entity.AdRequestLog;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdRequestLogRepository extends JpaRepository<AdRequestLog, Long> {
}
