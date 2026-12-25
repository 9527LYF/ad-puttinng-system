package com.example.feedmedia.repository;

import com.example.feedmedia.entity.ContentLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface ContentLikeRepository extends JpaRepository<ContentLike, Long> {
    boolean existsByContentIdAndUid(Long contentId, String uid);

    @Modifying(clearAutomatically = true)
    @Query("delete from ContentLike l where l.contentId = :contentId and l.uid = :uid")
    int deleteByContentIdAndUid(@Param("contentId") Long contentId, @Param("uid") String uid);

    List<ContentLike> findByContentIdInAndUid(Collection<Long> contentIds, String uid);
}
