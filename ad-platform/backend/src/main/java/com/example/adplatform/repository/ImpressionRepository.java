package com.example.adplatform.repository;

import com.example.adplatform.entity.Impression;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ImpressionRepository extends JpaRepository<Impression, Long> {
    boolean existsByRequestId(String requestId);
    boolean existsByServeId(String serveId);
    List<Impression> findByAdId(Long adId);
    long countByAdId(Long adId);
    long countByAdIdAndMediaMemberId(Long adId, Long mediaMemberId);
    long countByMediaMemberId(Long mediaMemberId);
}
