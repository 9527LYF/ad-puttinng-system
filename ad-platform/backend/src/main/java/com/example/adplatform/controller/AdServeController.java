package com.example.adplatform.controller;

import com.example.adplatform.dto.AdResponse;
import com.example.adplatform.service.AdServeService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/ads")
@CrossOrigin(origins = "*")
public class AdServeController {
    private final AdServeService adServeService;

    public AdServeController(AdServeService adServeService) {
        this.adServeService = adServeService;
    }

    @GetMapping("/serve")
    public ResponseEntity<?> serve(@RequestParam(defaultValue = "U001") String uid,
                                   @RequestParam(defaultValue = "") String slotId) {
        AdResponse ad = adServeService.serve(uid, slotId);
        if (ad == null) return ResponseEntity.ok(java.util.Map.of("ad", null));
        return ResponseEntity.ok(java.util.Map.of("ad", ad));
    }
}
