package com.example.ecommerce.repository;

import com.example.ecommerce.entity.Ad;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface AdRepository extends JpaRepository<Ad, Long> {
    Optional<Ad> findByPlatformAdId(Long platformAdId);
    List<Ad> findByPlatformAdIdIsNullOrderByIdAsc();
}
