package com.example.adplatform.repository;

import com.example.adplatform.entity.Impression;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface ImpressionRepository extends JpaRepository<Impression, Long> {
    boolean existsByRequestId(String requestId);
    boolean existsByServeId(String serveId);
    List<Impression> findByAdId(Long adId);
    long countByAdId(Long adId);
    long countByAdIdAndMediaMemberId(Long adId, Long mediaMemberId);
    long countByMediaMemberId(Long mediaMemberId);
    long countByAdIdIn(Collection<Long> adIds);

    @Query("select e.adId, count(e) from Impression e group by e.adId")
    List<Object[]> countGroupedByAd();

    @Query("select e.mediaMemberId, e.slotId, count(e) from Impression e " +
           "where e.mediaMemberId is not null and e.slotId is not null and e.slotId <> '' " +
           "group by e.mediaMemberId, e.slotId")
    List<Object[]> countGroupedByMediaAndSlot();

    @Query("select cast(e.createdAt as date), count(e) from Impression e " +
           "where e.createdAt >= :start group by cast(e.createdAt as date)")
    List<Object[]> countByDaySince(@Param("start") LocalDateTime start);

    @Query("select cast(e.createdAt as date), count(e) from Impression e " +
           "where e.createdAt >= :start and e.mediaMemberId = :mediaId group by cast(e.createdAt as date)")
    List<Object[]> countByDaySinceAndMedia(@Param("start") LocalDateTime start, @Param("mediaId") Long mediaId);

    @Query("select cast(e.createdAt as date), count(e) from Impression e " +
           "where e.createdAt >= :start and e.adId in :adIds group by cast(e.createdAt as date)")
    List<Object[]> countByDaySinceAndAdIds(@Param("start") LocalDateTime start, @Param("adIds") Collection<Long> adIds);
}
