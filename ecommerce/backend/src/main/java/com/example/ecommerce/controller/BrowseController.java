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
        Object pid = body.get("productId");
        if (pid == null) return ResponseEntity.badRequest().body("productId required");
        BrowseEvent event = browseService.record(uid, Long.valueOf(pid.toString()));
        return ResponseEntity.ok(Map.of("ok", true, "eventId", event.getId(), "synced", event.getSynced()));
    }

    @GetMapping("/browse/history")
    public Object history(@RequestParam(defaultValue = "U001") String uid) {
        return browseService.history(uid);
    }
}
