package com.example.adplatform.repository;

import com.example.adplatform.entity.PlatformSlot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PlatformSlotRepository extends JpaRepository<PlatformSlot, Long> {
    Optional<PlatformSlot> findBySlotKey(String slotKey);
    boolean existsByMediaMemberId(Long mediaMemberId);
}
