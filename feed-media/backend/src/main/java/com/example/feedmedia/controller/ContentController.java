package com.example.feedmedia.controller;

import com.example.feedmedia.entity.Content;
import com.example.feedmedia.repository.ContentRepository;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/content")
@CrossOrigin(origins = "*")
public class ContentController {
    private final ContentRepository contentRepository;

    public ContentController(ContentRepository contentRepository) {
        this.contentRepository = contentRepository;
    }

    @GetMapping
    public List<Content> list() {
        return contentRepository.findAll();
    }

    @GetMapping("/{id}")
    public Content get(@PathVariable Long id) {
        return contentRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("内容不存在"));
    }
}
