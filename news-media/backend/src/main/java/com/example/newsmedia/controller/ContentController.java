package com.example.newsmedia.controller;

import com.example.newsmedia.config.PlatformIdentity;
import com.example.newsmedia.entity.Content;
import com.example.newsmedia.repository.ContentRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/content")
public class ContentController {
    private final ContentRepository contentRepository;
    private final PlatformIdentity platformIdentity;

    public ContentController(ContentRepository contentRepository, PlatformIdentity platformIdentity) {
        this.contentRepository = contentRepository;
        this.platformIdentity = platformIdentity;
    }

    /**
     * 新闻列表：新增 q/category/page/size 筛选与分页。
     * 不传 page 时返回全量 List，兼容旧前端（只增不减）。
     */
    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) String q,
                                  @RequestParam(required = false) String category,
                                  @RequestParam(required = false) Integer page,
                                  @RequestParam(required = false) Integer size) {
        Specification<Content> spec = spec(q, category);
        Sort sort = Sort.by(Sort.Direction.DESC, "publishedAt");
        if (page == null) return ResponseEntity.ok(contentRepository.findAll(spec, sort));
        int p = Math.max(0, page);
        int s = (size == null || size < 1) ? 5 : Math.min(size, 50);
        Page<Content> resultPage = contentRepository.findAll(spec, PageRequest.of(p, s, sort));
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("content", resultPage.getContent());
        result.put("total", resultPage.getTotalElements());
        result.put("page", p);
        result.put("size", s);
        return ResponseEntity.ok(result);
    }

    private Specification<Content> spec(String q, String category) {
        String needle = q == null || q.isBlank() ? null : q.trim().toLowerCase();
        String cat = category == null || category.isBlank() || "全部".equals(category) ? null : category.trim();
        return (root, query, cb) -> {
            java.util.List<Predicate> ps = new ArrayList<>();
            if (needle != null) {
                String like = "%" + needle + "%";
                ps.add(cb.or(
                    cb.like(cb.lower(cb.coalesce(root.<String>get("title"), "")), like),
                    cb.like(cb.lower(cb.coalesce(root.<String>get("summary"), "")), like),
                    cb.like(cb.lower(cb.coalesce(root.<String>get("tags"), "")), like),
                    cb.like(cb.lower(cb.coalesce(root.<String>get("author"), "")), like)
                ));
            }
            if (cat != null) {
                ps.add(cb.or(
                    cb.like(cb.lower(cb.coalesce(root.<String>get("tags"), "")), "%" + cat.toLowerCase() + "%"),
                    cb.equal(root.get("source"), cat)
                ));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }

    /** 分类字典：只取 tags 列，避免加载正文与整行实体 */
    @GetMapping("/categories")
    public List<String> categories() {
        return contentRepository.findAllTagRows().stream()
            .flatMap(tags -> java.util.Arrays.stream(tags.split(",")))
            .map(String::trim).filter(s -> !s.isEmpty()).distinct().sorted().toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> get(@PathVariable Long id) {
        return contentRepository.findById(id)
            .<ResponseEntity<?>>map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.status(404).body(Map.of("error", "内容不存在")));
    }

    /** 真实阅读：每次打开文章详情按平台身份校验后 views +1，计数持久化在 content.views。 */
    @PostMapping("/{id}/view")
    @Transactional
    public ResponseEntity<?> view(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        String token = body == null || body.get("token") == null ? null : String.valueOf(body.get("token"));
        if (platformIdentity.verify(token) == null) {
            return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
        }
        if (!contentRepository.existsById(id)) {
            return ResponseEntity.status(404).body(Map.of("error", "内容不存在"));
        }
        contentRepository.incrementViews(id);
        Content c = contentRepository.findById(id).orElse(null);
        int views = c == null || c.getViews() == null ? 0 : c.getViews();
        return ResponseEntity.ok(Map.of("views", views));
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase().contains(needle);
    }
}
