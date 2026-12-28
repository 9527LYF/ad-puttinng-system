package com.example.adplatform.repository;

import com.example.adplatform.entity.PlatformUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PlatformUserRepository extends JpaRepository<PlatformUser, Long> {
    Optional<PlatformUser> findByUsername(String username);
    Optional<PlatformUser> findByToken(String token);
    boolean existsByMemberId(Long memberId);
}
