package com.example.newsmedia.repository;

import com.example.newsmedia.entity.Content;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContentRepository extends JpaRepository<Content, Long> {

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Content c set c.views = coalesce(c.views, 0) + 1 where c.id = :id")
    int incrementViews(@Param("id") Long id);
}
