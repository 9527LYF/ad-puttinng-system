package com.example.adplatform.controller;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.entity.Settlement;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.ClickRepository;
import com.example.adplatform.repository.ImpressionRepository;
import com.example.adplatform.repository.SettlementRepository;
import com.example.adplatform.service.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/report")
@CrossOrigin(origins = "*")
public class ReportController {
    private final AdRepository adRepository;
    private final ImpressionRepository impressionRepository;
    private final ClickRepository clickRepository;
    private final SettlementRepository settlementRepository;
    private final AuthService authService;

    public ReportController(AdRepository adRepository, ImpressionRepository impressionRepository,
                            ClickRepository clickRepository, SettlementRepository settlementRepository,
                            AuthService authService) {
        this.adRepository = adRepository;
        this.impressionRepository = impressionRepository;
        this.clickRepository = clickRepository;
        this.settlementRepository = settlementRepository;
        this.authService = authService;
    }

    @GetMapping("/ads")
    public ResponseEntity<?> adReport(@RequestHeader(value = "X-Token", required = false) String token) {
        PlatformUser user = authService.requireRole(token, "ADVERTISER", "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要投放商权限"));

        List<Map<String, Object>> rows = new ArrayList<>();
        List<Ad> ads = adRepository.findAll();
        if (user.getMemberId() != null) {
            ads = ads.stream().filter(a -> user.getMemberId().equals(a.getMemberId())).toList();
        }
        for (Ad ad : ads) {
            long imp = impressionRepository.countByAdId(ad.getId());
            long clk = clickRepository.countByAdId(ad.getId());
            double ctr = imp == 0 ? 0 : (clk * 100.0 / imp);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("adId", ad.getId());
            row.put("title", ad.getTitle());
            row.put("billingType", ad.getBillingType());
            row.put("impressions", imp);
            row.put("clicks", clk);
            row.put("ctr", Math.round(ctr * 100) / 100.0);
            row.put("budget", ad.getBudget());
            rows.add(row);
        }
        return ResponseEntity.ok(rows);
    }

    @GetMapping("/settlements")
    public ResponseEntity<?> settlements(@RequestHeader(value = "X-Token", required = false) String token) {
        PlatformUser user = authService.requireRole(token, "SLOT_PROVIDER", "ADMIN");
        if (user == null) return ResponseEntity.status(403).body(Map.of("error", "需要广告位提供者权限"));
        return ResponseEntity.ok(settlementRepository.findAll());
    }
}
