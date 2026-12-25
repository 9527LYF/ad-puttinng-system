package com.example.feedmedia.controller;

import com.example.feedmedia.config.PlatformIdentity;
import com.example.feedmedia.entity.Content;
import com.example.feedmedia.entity.FeedComment;
import com.example.feedmedia.repository.ContentRepository;
import com.example.feedmedia.service.FeedInteractionService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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

    public ContentController(ContentRepository contentRepository, PlatformIdentity platformIdentity,
                             FeedInteractionService interactionService) {
        this.contentRepository = contentRepository;
        this.platformIdentity = platformIdentity;
        this.interactionService = interactionService;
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

        String uid = resolveUid(headerToken != null && !headerToken.isBlank() ? headerToken : token);
        List<Content> visible;
        if (page == null) {
            visible = all;
        } else {
            int p = Math.max(0, page);
            int s = (size == null || size < 1) ? 5 : Math.min(size, 50);
            int from = Math.min(p * s, all.size());
            int to = Math.min(from + s, all.size());
            visible = all.subList(from, to);
        }
        for (Content c : visible) {
            c.setLikedByMe(uid != null && interactionService.liked(c.getId(), uid));
            c.setSharedByMe(uid != null && interactionService.shared(c.getId(), uid));
        }
        if (page == null) return ResponseEntity.ok(visible);
        int p = Math.max(0, page);
        int s = (size == null || size < 1) ? 5 : Math.min(size, 50);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("content", visible);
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
