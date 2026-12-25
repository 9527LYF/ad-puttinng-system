package com.example.feedmedia.repository;

import com.example.feedmedia.entity.ContentShare;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ContentShareRepository extends JpaRepository<ContentShare, Long> {
    boolean existsByContentIdAndUid(Long contentId, String uid);

    @Modifying(clearAutomatically = true)
    @Query("delete from ContentShare s where s.contentId = :contentId and s.uid = :uid")
    int deleteByContentIdAndUid(@Param("contentId") Long contentId, @Param("uid") String uid);

    List<ContentShare> findByContentIdInAndUid(Collection<Long> contentIds, String uid);
}
