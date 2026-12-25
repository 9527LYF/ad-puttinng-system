package com.example.ecommerce.repository;

import com.example.ecommerce.entity.BrowseEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BrowseEventRepository extends JpaRepository<BrowseEvent, Long> {
    List<BrowseEvent> findByPlatformUidOrderByCreatedAtDesc(String platformUid);
    List<BrowseEvent> findBySyncedFalseOrderByIdAsc();
    List<BrowseEvent> findTop100BySyncedFalseOrderByIdAsc();
}
