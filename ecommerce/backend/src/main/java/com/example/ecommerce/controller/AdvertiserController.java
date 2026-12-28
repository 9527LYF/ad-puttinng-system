package com.example.ecommerce.controller;

import com.example.ecommerce.config.MerchantAuth;
import com.example.ecommerce.entity.Ad;
import com.example.ecommerce.service.AdService;
import org.springframework.beans.factory.annotation.Value;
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
public class AdvertiserController {
    private static final long MAX_UPLOAD = 5 * 1024 * 1024;
    private static final Set<String> ALLOWED_TYPES = Set.of(
        "image/jpeg", "image/png", "image/gif", "image/webp", "image/bmp");
    private static final Set<String> ALLOWED_EXT = Set.of(".jpg", ".jpeg", ".png", ".gif", ".webp", ".bmp");

    private final AdService adService;
    private final MerchantAuth merchantAuth;

    @Value("${upload.dir:uploads}")
    private String uploadDir;

    public AdvertiserController(AdService adService, MerchantAuth merchantAuth) {
        this.adService = adService;
        this.merchantAuth = merchantAuth;
    }

    /** 素材上传：商家 token 鉴权 + 类型/扩展名/大小校验。 */
    @PostMapping("/upload")
    public ResponseEntity<?> upload(@RequestHeader(value = "X-Token", required = false) String token,
                                    @RequestParam("file") MultipartFile file) {
        ResponseEntity<?> denied = denyIfNotUploader(token);
        if (denied != null) return denied;
        if (file == null || file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "文件为空"));
        }
        if (file.getSize() > MAX_UPLOAD) {
            return ResponseEntity.badRequest().body(Map.of("error", "图片不能超过 5MB"));
        }
        String type = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        boolean extOk = ALLOWED_EXT.stream().anyMatch(name::endsWith);
        boolean typeOk = ALLOWED_TYPES.contains(type);
        if (!typeOk || !extOk) {
            return ResponseEntity.badRequest().body(Map.of("error", "仅支持 jpg/png/gif/webp/bmp 图片"));
        }
        try {
            Path uploadPath = Paths.get(uploadDir).toAbsolutePath();
            Files.createDirectories(uploadPath);
            String safe = Paths.get(name).getFileName().toString().replaceAll("[^a-zA-Z0-9._-]", "_");
            String filename = System.currentTimeMillis() + "_" + safe;
            Files.copy(file.getInputStream(), uploadPath.resolve(filename), StandardCopyOption.REPLACE_EXISTING);
            return ResponseEntity.ok(Map.of("url", "/uploads/" + filename));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", "上传失败"));
        }
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestHeader(value = "X-Token", required = false) String token,
                                    @RequestBody Map<String, Object> body) {
        ResponseEntity<?> denied = denyIfNotMerchant(token);
        if (denied != null) return denied;
        try {
            return ResponseEntity.ok(adService.create(body, token));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping
    public ResponseEntity<?> list(@RequestHeader(value = "X-Token", required = false) String token,
                                  @RequestParam(required = false) String status,
                                  @RequestParam(required = false) Integer page,
                                  @RequestParam(required = false) Integer size) {
        ResponseEntity<?> denied = denyIfNotMerchant(token);
        if (denied != null) return denied;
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

    /** 投放报表经平台服务账号拉取，必须商家登录后才能访问。 */
    @GetMapping("/report")
    public ResponseEntity<?> report(@RequestHeader(value = "X-Token", required = false) String token) {
        ResponseEntity<?> denied = denyIfNotMerchant(token);
        if (denied != null) return denied;
        return ResponseEntity.ok(adService.report());
    }

    /** 真实标签目录同样只对已登录商家开放。 */
    @GetMapping("/tags")
    public ResponseEntity<?> tags(@RequestHeader(value = "X-Token", required = false) String token) {
        ResponseEntity<?> denied = denyIfNotMerchant(token);
        if (denied != null) return denied;
        return ResponseEntity.ok(adService.tagOptions());
    }

    private ResponseEntity<?> denyIfNotMerchant(String token) {
        MerchantAuth.Status auth = merchantAuth.authorize(token);
        if (auth == MerchantAuth.Status.OK) return null;
        if (auth == MerchantAuth.Status.FORBIDDEN) {
            return ResponseEntity.status(403).body(Map.of("error", "仅商家账号可操作广告"));
        }
        return ResponseEntity.status(401).body(Map.of("error", "请先登录商家账号"));
    }

    private ResponseEntity<?> denyIfNotUploader(String token) {
        MerchantAuth.Status auth = merchantAuth.authorizeUpload(token);
        if (auth == MerchantAuth.Status.OK) return null;
        if (auth == MerchantAuth.Status.FORBIDDEN) {
            return ResponseEntity.status(403).body(Map.of("error", "仅商家或平台管理员可上传广告素材"));
        }
        return ResponseEntity.status(401).body(Map.of("error", "请先登录商家或平台管理员账号"));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<?> onTooLarge(MaxUploadSizeExceededException e) {
        return ResponseEntity.status(413).body(Map.of("error", "图片不能超过 5MB"));
    }
}
