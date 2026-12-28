package com.example.adplatform.repository;

import com.example.adplatform.entity.AdRequestLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AdRequestLogRepository extends JpaRepository<AdRequestLog, Long> {
    List<AdRequestLog> findByUidAndCreatedAtAfter(String uid, LocalDateTime createdAt);

    List<AdRequestLog> findByUid(String uid);

    long countByUid(String uid);

    long countByUidAndSlotId(String uid, String slotId);

    Optional<AdRequestLog> findByServeId(String serveId);

    @Query("select l.adId, count(l) from AdRequestLog l "
        + "where l.uid = :uid and l.fallback = false and l.createdAt > :since group by l.adId")
    List<Object[]> countNormalByUidSince(@Param("uid") String uid, @Param("since") LocalDateTime since);

    @Query("select l.adId, max(l.createdAt) from AdRequestLog l where l.uid = :uid group by l.adId")
    List<Object[]> findLastServedAtByUid(@Param("uid") String uid);
}
