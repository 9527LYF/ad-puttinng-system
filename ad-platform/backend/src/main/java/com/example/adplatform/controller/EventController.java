package com.example.adplatform.controller;

import com.example.adplatform.dto.BrowseEventRequest;
import com.example.adplatform.service.InterestService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/events")
@CrossOrigin(origins = "*")
public class EventController {
    private final InterestService interestService;

    public EventController(InterestService interestService) {
        this.interestService = interestService;
    }

    @PostMapping("/browse")
    public ResponseEntity<?> browse(@RequestBody BrowseEventRequest request) {
        List<String> tags = new ArrayList<>();
        if (request.getTags() != null) tags.addAll(request.getTags());
        if (request.getCategory() != null && !request.getCategory().isBlank() && !tags.contains(request.getCategory())) {
            tags.add(request.getCategory());
        }
        interestService.addTags(request.getPlatformUid(), tags);
        return ResponseEntity.ok(Map.of("ok", true, "uid", request.getPlatformUid(), "tags", tags));
    }
}
