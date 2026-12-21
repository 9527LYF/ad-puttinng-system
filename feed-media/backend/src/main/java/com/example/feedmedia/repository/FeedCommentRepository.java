package com.example.feedmedia.repository;

import com.example.feedmedia.entity.FeedComment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FeedCommentRepository extends JpaRepository<FeedComment, Long> {
    List<FeedComment> findByContentIdOrderByIdAsc(Long contentId);
    long countByContentId(Long contentId);
}
