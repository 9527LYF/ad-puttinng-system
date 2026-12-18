package com.example.feedmedia.controller;

import com.example.feedmedia.entity.Content;
import com.example.feedmedia.repository.ContentRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/content")
@CrossOrigin(origins = "*")
public class ContentController {
    private final ContentRepository contentRepository;

    public ContentController(ContentRepository contentRepository) {
        this.contentRepository = contentRepository;
    }

    /**
     * 信息流列表：新增 q/tag/page/size 筛选与分页。
     * 不传 page 时返回全量 List，兼容旧前端（只增不减）。
     */
    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) String q,
                                  @RequestParam(required = false) String tag,
                                  @RequestParam(required = false) Integer page,
                                  @RequestParam(required = false) Integer size) {
        List<Content> all = contentRepository.findAll();
        if (q != null && !q.isBlank()) {
            String needle = q.trim().toLowerCase();
            all = all.stream().filter(c ->
                contains(c.getTitle(), needle) || contains(c.getSummary(), needle)
                    || contains(c.getAuthor(), needle) || contains(c.getTags(), needle)
            ).toList();
        }
        if (tag != null && !tag.isBlank() && !"全部".equals(tag)) {
            String needle = tag.trim().toLowerCase();
            all = all.stream().filter(c -> contains(c.getTags(), needle)).toList();
        }
        all = all.stream().sorted(Comparator.comparing(Content::getPublishedAt,
            Comparator.nullsLast(Comparator.reverseOrder()))).toList();

        if (page == null) return ResponseEntity.ok(all);
        int p = Math.max(0, page);
        int s = (size == null || size < 1) ? 5 : Math.min(size, 50);
        int from = Math.min(p * s, all.size());
        int to = Math.min(from + s, all.size());
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("content", all.subList(from, to));
        result.put("total", all.size());
        result.put("page", p);
        result.put("size", s);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/tags")
    public List<String> tags() {
        return contentRepository.findAll().stream()
            .filter(c -> c.getTags() != null && !c.getTags().isBlank())
            .flatMap(c -> java.util.Arrays.stream(c.getTags().split(",")))
            .map(String::trim).filter(s -> !s.isEmpty()).distinct().sorted().toList();
    }

    @GetMapping("/{id}")
    public Content get(@PathVariable Long id) {
        return contentRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("内容不存在"));
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase().contains(needle);
    }
}
