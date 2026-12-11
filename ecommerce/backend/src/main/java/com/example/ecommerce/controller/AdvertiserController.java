package com.example.ecommerce.controller;

import com.example.ecommerce.entity.Ad;
import com.example.ecommerce.service.AdService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ads")
@CrossOrigin(origins = "*")
public class AdvertiserController {
    private final AdService adService;

    public AdvertiserController(AdService adService) {
        this.adService = adService;
    }

    @PostMapping("/upload")
    public ResponseEntity<?> upload(@RequestParam("file") MultipartFile file) {
        try {
            String dir = System.getProperty("user.dir", ".");
            Path uploadDir = Paths.get(dir, "uploads");
            Files.createDirectories(uploadDir);
            String filename = System.currentTimeMillis() + "_" + file.getOriginalFilename();
            Files.copy(file.getInputStream(), uploadDir.resolve(filename), StandardCopyOption.REPLACE_EXISTING);
            return ResponseEntity.ok(Map.of("url", "/uploads/" + filename));
        } catch (Exception e) {
            return ResponseEntity.status(500).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody Map<String, Object> body) {
        return ResponseEntity.ok(adService.create(body));
    }

    @GetMapping
    public List<Ad> list() {
        adService.syncFromPlatform();
        return adService.list();
    }

    @GetMapping("/report")
    public List<Map<String, Object>> report() {
        return adService.report();
    }
}
