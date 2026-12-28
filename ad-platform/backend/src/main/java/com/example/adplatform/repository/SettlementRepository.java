package com.example.adplatform.repository;

import com.example.adplatform.entity.Settlement;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface SettlementRepository extends JpaRepository<Settlement, Long>, JpaSpecificationExecutor<Settlement> {
    long countByMediaMemberId(Long mediaMemberId);
    long countByAdIdIn(Collection<Long> adIds);
    boolean existsByMediaMemberId(Long mediaMemberId);

    @Query("select coalesce(sum(s.amount), 0) from Settlement s")
    double sumAllAmount();

    @Query("select coalesce(sum(s.amount), 0) from Settlement s where s.mediaMemberId = :mediaId")
    double sumAmountByMediaMemberId(@Param("mediaId") Long mediaId);

    @Query("select coalesce(sum(s.amount), 0) from Settlement s where s.adId in :adIds")
    double sumAmountByAdIdIn(@Param("adIds") Collection<Long> adIds);

    @Query("select distinct s.adId from Settlement s where s.mediaMemberId = :mediaId")
    List<Long> findAdIdsByMediaMemberId(@Param("mediaId") Long mediaId);
}
