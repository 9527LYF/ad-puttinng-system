package com.example.adplatform.repository;

import com.example.adplatform.entity.CpmProgress;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CpmProgressRepository extends JpaRepository<CpmProgress, Long> {
    Optional<CpmProgress> findByAdIdAndMediaMemberId(Long adId, Long mediaMemberId);
}
