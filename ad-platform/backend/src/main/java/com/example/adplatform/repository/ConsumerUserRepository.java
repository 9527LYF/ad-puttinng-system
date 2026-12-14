package com.example.adplatform.repository;

import com.example.adplatform.entity.ConsumerUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ConsumerUserRepository extends JpaRepository<ConsumerUser, Long> {
    Optional<ConsumerUser> findByUsername(String username);
    Optional<ConsumerUser> findByPlatformUid(String platformUid);
}
