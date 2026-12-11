package com.example.adplatform.repository;

import com.example.adplatform.entity.UserInterest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserInterestRepository extends JpaRepository<UserInterest, Long> {
    List<UserInterest> findByPlatformUidOrderByWeightDesc(String platformUid);
    Optional<UserInterest> findByPlatformUidAndTag(String platformUid, String tag);
    List<UserInterest> findAllByPlatformUid(String platformUid);
}
