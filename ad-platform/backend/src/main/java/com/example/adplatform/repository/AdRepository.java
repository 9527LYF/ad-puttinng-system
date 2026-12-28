package com.example.adplatform.repository;

import com.example.adplatform.entity.Ad;
import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface AdRepository extends JpaRepository<Ad, Long> {
    List<Ad> findByStatus(String status);
    Optional<Ad> findByMemberIdAndExternalId(Long memberId, String externalId);
    boolean existsByMemberId(Long memberId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Ad a where a.id = :id")
    Optional<Ad> findByIdForUpdate(@Param("id") Long id);
}
