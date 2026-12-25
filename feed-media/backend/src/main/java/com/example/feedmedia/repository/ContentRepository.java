package com.example.feedmedia.repository;

import com.example.feedmedia.entity.Content;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface ContentRepository extends JpaRepository<Content, Long>, JpaSpecificationExecutor<Content> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Content c set c.likes = coalesce(c.likes, 0) + 1 where c.id = :id")
    int incrementLikes(@Param("id") Long id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Content c set c.likes = case when coalesce(c.likes, 0) > 0 then c.likes - 1 else 0 end where c.id = :id")
    int decrementLikes(@Param("id") Long id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Content c set c.shares = coalesce(c.shares, 0) + 1 where c.id = :id")
    int incrementShares(@Param("id") Long id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Content c set c.shares = case when coalesce(c.shares, 0) > 0 then c.shares - 1 else 0 end where c.id = :id")
    int decrementShares(@Param("id") Long id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Content c set c.comments = :count where c.id = :id")
    int setComments(@Param("id") Long id, @Param("count") int count);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Content c where c.id = :id")
    Optional<Content> findByIdForUpdate(@Param("id") Long id);

    @Query("select c.tags from Content c where c.tags is not null and c.tags <> ''")
    List<String> findAllTagRows();
}
