package com.example.adplatform.repository;

import com.example.adplatform.entity.InterestAudit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface InterestAuditRepository extends JpaRepository<InterestAudit, Long> {
    List<InterestAudit> findByPlatformUidOrderByCreatedAtDesc(String platformUid);
}
