package com.example.newsmedia.repository;

import com.example.newsmedia.entity.AdSlot;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface AdSlotRepository extends JpaRepository<AdSlot, Long> {
    Optional<AdSlot> findByPlatformSlotId(String platformSlotId);
}
