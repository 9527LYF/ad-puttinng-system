package com.example.newsmedia.controller;

import com.example.newsmedia.config.PlatformIdentity;
import com.example.newsmedia.entity.Content;
import com.example.newsmedia.repository.ContentRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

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
        List<Content> all = contentRepository.findAll();
        if (q != null && !q.isBlank()) {
            String needle = q.trim().toLowerCase();
            all = all.stream().filter(c ->
                contains(c.getTitle(), needle) || contains(c.getSummary(), needle)
                    || contains(c.getTags(), needle) || contains(c.getAuthor(), needle)
            ).toList();
        }
        if (category != null && !category.isBlank() && !"全部".equals(category)) {
            String cat = category.trim();
            all = all.stream().filter(c -> contains(c.getTags(), cat.toLowerCase())
                || cat.equals(c.getSource())).toList();
        }
        // 默认按发布时间倒序，无发布时间的排最后
        all = all.stream().sorted(Comparator.comparing(Content::getPublishedAt,
            java.util.Comparator.nullsLast(java.util.Comparator.reverseOrder()))).toList();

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

    /** 分类字典：从文章 tags 中提取，供前端筛选控件 */
    @GetMapping("/categories")
    public List<String> categories() {
        return contentRepository.findAll().stream()
            .filter(c -> c.getTags() != null && !c.getTags().isBlank())
            .flatMap(c -> java.util.Arrays.stream(c.getTags().split(",")))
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
