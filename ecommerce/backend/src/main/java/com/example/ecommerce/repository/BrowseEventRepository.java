package com.example.ecommerce.repository;

import com.example.ecommerce.entity.BrowseEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface BrowseEventRepository extends JpaRepository<BrowseEvent, Long> {
    List<BrowseEvent> findByPlatformUidOrderByCreatedAtDesc(String platformUid);
    List<BrowseEvent> findBySyncedFalseOrderByIdAsc();

    /** 可补报事件：未同步且尝试次数未达上限；已耗尽的事件留在库里但不再占用扫描窗口（避免队头阻塞）。 */
    @Query("select e from BrowseEvent e where e.synced = false and coalesce(e.syncAttempts, 0) < :maxAttempts "
        + "order by e.id asc")
    List<BrowseEvent> findRetryable(@Param("maxAttempts") int maxAttempts, Pageable pageable);
}
