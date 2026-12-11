package com.example.newsmedia.repository;

import com.example.newsmedia.entity.Content;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContentRepository extends JpaRepository<Content, Long> {
}
