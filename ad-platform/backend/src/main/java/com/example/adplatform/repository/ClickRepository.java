package com.example.adplatform.repository;

import com.example.adplatform.entity.Click;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClickRepository extends JpaRepository<Click, Long> {
    boolean existsByRequestId(String requestId);
    boolean existsByServeId(String serveId);
    long countByAdId(Long adId);
    long countByMediaMemberId(Long mediaMemberId);
}
