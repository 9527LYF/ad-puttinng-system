package com.example.ecommerce.controller;

import com.example.ecommerce.entity.BrowseEvent;
import com.example.ecommerce.service.BrowseService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api")
@CrossOrigin(origins = "*")
public class BrowseController {
    private final BrowseService browseService;

    public BrowseController(BrowseService browseService) {
        this.browseService = browseService;
    }

    @PostMapping("/browse")
    public ResponseEntity<?> browse(@RequestBody Map<String, Object> body) {
        String uid = String.valueOf(body.getOrDefault("uid", "U001"));
        String token = body.get("token") == null ? "" : String.valueOf(body.get("token"));
        Object pid = body.get("productId");
        if (pid == null) return ResponseEntity.badRequest().body("productId required");
        BrowseEvent event = browseService.record(uid, Long.valueOf(pid.toString()), token);
        return ResponseEntity.ok(Map.of("ok", true, "eventId", event.getId(), "synced", event.getSynced()));
    }

    /**
     * 浏览历史：新增 page/size，不传 page 时返回全量 List（兼容旧调用）。
     */
    @GetMapping("/browse/history")
    public Object history(@RequestParam(defaultValue = "U001") String uid,
                          @RequestParam(required = false) Integer page,
                          @RequestParam(required = false) Integer size) {
        if (page == null) return browseService.history(uid);
        int s = (size == null || size < 1) ? 10 : Math.min(size, 100);
        return browseService.historyPage(uid, page, s);
    }
}
