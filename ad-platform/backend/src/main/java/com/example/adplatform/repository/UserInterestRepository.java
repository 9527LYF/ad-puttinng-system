package com.example.adplatform.repository;

import com.example.adplatform.entity.UserInterest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface UserInterestRepository extends JpaRepository<UserInterest, Long> {
    List<UserInterest> findByPlatformUidOrderByWeightDesc(String platformUid);
    Optional<UserInterest> findByPlatformUidAndTag(String platformUid, String tag);
    List<UserInterest> findAllByPlatformUid(String platformUid);

    @Query("select trim(u.tag), count(distinct u.platformUid), sum(u.weight) from UserInterest u " +
           "where u.platformUid is not null and u.tag is not null and u.weight > 0 group by trim(u.tag)")
    List<Object[]> findTagStats();
}
