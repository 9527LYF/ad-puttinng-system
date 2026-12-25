package com.example.feedmedia.controller;

import com.example.feedmedia.config.PlatformIdentity;
import com.example.feedmedia.entity.Content;
import com.example.feedmedia.entity.FeedComment;
import com.example.feedmedia.repository.ContentRepository;
import com.example.feedmedia.service.FeedInteractionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/content")
public class ContentController {
    private final ContentRepository contentRepository;
    private final PlatformIdentity platformIdentity;
    private final FeedInteractionService interactionService;
    private final com.example.feedmedia.repository.ContentLikeRepository likeRepository;
    private final com.example.feedmedia.repository.ContentShareRepository shareRepository;

    public ContentController(ContentRepository contentRepository, PlatformIdentity platformIdentity,
                             FeedInteractionService interactionService,
                             com.example.feedmedia.repository.ContentLikeRepository likeRepository,
                             com.example.feedmedia.repository.ContentShareRepository shareRepository) {
        this.contentRepository = contentRepository;
        this.platformIdentity = platformIdentity;
        this.interactionService = interactionService;
        this.likeRepository = likeRepository;
        this.shareRepository = shareRepository;
    }

    /**
     * 信息流列表：q/tag/page/size 筛选与分页；传 token 时附带当前用户的点赞/转发状态。
     * 不传 page 时返回全量 List，兼容旧前端（只增不减）。
     */
    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) String q,
                                  @RequestParam(required = false) String tag,
                                  @RequestParam(required = false) Integer page,
                                  @RequestParam(required = false) Integer size,
                                  @RequestParam(required = false) String token,
                                  @RequestHeader(value = "X-Token", required = false) String headerToken) {
        Specification<Content> spec = spec(q, tag);
        Sort sort = Sort.by(Sort.Direction.DESC, "publishedAt");
        List<Content> visible;
        long total;
        int p = page == null ? 0 : Math.max(0, page);
        int s = (size == null || size < 1) ? 5 : Math.min(size, 50);
        if (page == null) {
            visible = contentRepository.findAll(spec, sort);
            total = visible.size();
        } else {
            Page<Content> resultPage = contentRepository.findAll(spec, PageRequest.of(p, s, sort));
            visible = resultPage.getContent();
            total = resultPage.getTotalElements();
        }
        String uid = resolveUid(headerToken != null && !headerToken.isBlank() ? headerToken : token);
        List<Long> ids = visible.stream().map(Content::getId).toList();
        Set<Long> likedIds = Collections.emptySet();
        Set<Long> sharedIds = Collections.emptySet();
        if (uid != null && !ids.isEmpty()) {
            likedIds = likeRepository.findByContentIdInAndUid(ids, uid).stream()
                .map(com.example.feedmedia.entity.ContentLike::getContentId).collect(Collectors.toSet());
            sharedIds = shareRepository.findByContentIdInAndUid(ids, uid).stream()
                .map(com.example.feedmedia.entity.ContentShare::getContentId).collect(Collectors.toSet());
        }
        for (Content c : visible) {
            c.setLikedByMe(uid != null && likedIds.contains(c.getId()));
            c.setSharedByMe(uid != null && sharedIds.contains(c.getId()));
        }
        if (page == null) return ResponseEntity.ok(visible);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", visible);
        result.put("total", total);
        result.put("page", p);
        result.put("size", s);
        return ResponseEntity.ok(result);
    }

    private Specification<Content> spec(String q, String tag) {
        String needle = q == null || q.isBlank() ? null : q.trim().toLowerCase();
        String tagNeedle = tag == null || tag.isBlank() || "全部".equals(tag) ? null : tag.trim().toLowerCase();
        return (root, query, cb) -> {
            java.util.List<Predicate> ps = new ArrayList<>();
            if (needle != null) {
                String like = "%" + needle + "%";
                ps.add(cb.or(
                    cb.like(cb.lower(cb.coalesce(root.<String>get("title"), "")), like),
                    cb.like(cb.lower(cb.coalesce(root.<String>get("summary"), "")), like),
                    cb.like(cb.lower(cb.coalesce(root.<String>get("author"), "")), like),
                    cb.like(cb.lower(cb.coalesce(root.<String>get("tags"), "")), like)
                ));
            }
            if (tagNeedle != null) {
                ps.add(cb.like(cb.lower(cb.coalesce(root.<String>get("tags"), "")), "%" + tagNeedle + "%"));
            }
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }

    @GetMapping("/tags")
    public List<String> tags() {
        return contentRepository.findAllTagRows().stream()
            .flatMap(tags -> java.util.Arrays.stream(tags.split(",")))
            .map(String::trim).filter(s -> !s.isEmpty()).distinct().sorted().toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> get(@PathVariable Long id, @RequestParam(required = false) String token,
                                 @RequestHeader(value = "X-Token", required = false) String headerToken) {
        Content c = contentRepository.findById(id).orElse(null);
        if (c == null) return ResponseEntity.status(404).body(Map.of("error", "内容不存在"));
        String uid = resolveUid(headerToken != null && !headerToken.isBlank() ? headerToken : token);
        c.setLikedByMe(uid != null && interactionService.liked(id, uid));
        c.setSharedByMe(uid != null && interactionService.shared(id, uid));
        return ResponseEntity.ok(c);
    }

    // ===== 真实互动（第三轮验收反馈）：点赞/转发/评论，均需有效平台身份 token =====

    @PostMapping("/{id}/like")
    public ResponseEntity<?> like(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        Map<String, String> who = platformIdentity.verify(tokenOf(body));
        if (who == null) return unauthorized();
        try {
            return ResponseEntity.ok(interactionService.toggleLike(id, who.get("uid")));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/{id}/share")
    public ResponseEntity<?> share(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        Map<String, String> who = platformIdentity.verify(tokenOf(body));
        if (who == null) return unauthorized();
        try {
            return ResponseEntity.ok(interactionService.toggleShare(id, who.get("uid")));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/{id}/comments")
    public ResponseEntity<?> comments(@PathVariable Long id) {
        try {
            List<FeedComment> list = interactionService.comments(id);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("comments", list);
            out.put("total", list.size());
            return ResponseEntity.ok(out);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/{id}/comments")
    public ResponseEntity<?> addComment(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        Map<String, String> who = platformIdentity.verify(tokenOf(body));
        if (who == null) return unauthorized();
        try {
            String bodyText = body == null || body.get("body") == null ? "" : String.valueOf(body.get("body"));
            Map<String, Object> out = interactionService.addComment(id, who.get("uid"), who.get("username"), bodyText);
            return ResponseEntity.ok(out);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    private String resolveUid(String token) {
        Map<String, String> who = platformIdentity.verify(token);
        return who == null ? null : who.get("uid");
    }

    private static String tokenOf(Map<String, Object> body) {
        if (body == null || body.get("token") == null) return null;
        return String.valueOf(body.get("token"));
    }

    private static ResponseEntity<?> unauthorized() {
        return ResponseEntity.status(401).body(Map.of("error", "请先登录"));
    }

    private static boolean contains(String value, String needle) {
        return value != null && value.toLowerCase().contains(needle);
    }
}
