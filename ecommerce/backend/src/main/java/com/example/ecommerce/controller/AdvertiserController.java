package com.example.ecommerce.controller;

import com.example.ecommerce.entity.Ad;
import com.example.ecommerce.service.AdService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.*;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/ads")
@CrossOrigin(origins = "*")
public class AdvertiserController {
    private static final long MAX_UPLOAD = 5 * 1024 * 1024;
    private static final Set<String> ALLOWED_TYPES = Set.of(
        "image/jpeg", "image/png", "image/gif", "image/webp", "image/bmp");
    private static final Set<String> ALLOWED_EXT = Set.of(".jpg", ".jpeg", ".png", ".gif", ".webp", ".bmp");

    private final AdService adService;

    public AdvertiserController(AdService adService) {
        this.adService = adService;
    }

    /** 素材上传：服务端类型白名单 + 大小校验（前端校验之外的兜底） */
    @PostMapping("/upload")
    public ResponseEntity<?> upload(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "文件为空"));
        }
        if (file.getSize() > MAX_UPLOAD) {
            return ResponseEntity.badRequest().body(Map.of("error", "图片不能超过 5MB"));
        }
        String type = file.getContentType();
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        boolean extOk = ALLOWED_EXT.stream().anyMatch(name::endsWith);
        boolean typeOk = type != null && ALLOWED_TYPES.contains(type.toLowerCase());
        if (!typeOk || !extOk) {
            return ResponseEntity.badRequest().body(Map.of("error", "仅支持 jpg/png/gif/webp/bmp 图片"));
        }
        try {
            String dir = System.getProperty("user.dir", ".");
            Path uploadDir = Paths.get(dir, "uploads");
            Files.createDirectories(uploadDir);
            // 只保留安全文件名，避免路径穿越
            String safe = Paths.get(name).getFileName().toString().replaceAll("[^a-zA-Z0-9._-]", "_");
            String filename = System.currentTimeMillis() + "_" + safe;
            Files.copy(file.getInputStream(), uploadDir.resolve(filename), StandardCopyOption.REPLACE_EXISTING);
            return ResponseEntity.ok(Map.of("url", "/uploads/" + filename));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "上传失败"));
        }
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(adService.create(body));
    }

    /**
     * 广告列表：新增 status/page/size，不传 page 时返回全量 List（只增不减）。
     */
    @GetMapping
    public ResponseEntity<?> list(@RequestParam(required = false) String status,
                                  @RequestParam(required = false) Integer page,
                                  @RequestParam(required = false) Integer size) {
        adService.syncFromPlatform();
        List<Ad> all = adService.list(status);
        if (page == null) return ResponseEntity.ok(all);
        int p = Math.max(0, page);
        int s = (size == null || size < 1) ? 10 : Math.min(size, 100);
        int from = Math.min(p * s, all.size());
        int to = Math.min(from + s, all.size());
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("content", all.subList(from, to));
        result.put("total", all.size());
        result.put("page", p);
        result.put("size", s);
        return ResponseEntity.ok(result);
    }

    @GetMapping("/report")
    public List<Map<String, Object>> report() {
        return adService.report();
    }

    /** 4B 验收反馈：真实用户兴趣标签选项，供创建广告多选下拉。 */
    @GetMapping("/tags")
    public List<Map<String, Object>> tags() {
        return adService.tagOptions();
    }

    /** 超大文件上传（Spring multipart 上限）返回友好错误，避免裸 413 页面 */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<?> onTooLarge(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(413).body(Map.of("error", "图片不能超过 5MB"));
    }
}
