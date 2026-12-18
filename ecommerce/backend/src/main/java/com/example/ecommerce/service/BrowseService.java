package com.example.ecommerce.service;

import com.example.ecommerce.config.CrossSiteClient;
import com.example.ecommerce.dto.BrowseReportRequest;
import com.example.ecommerce.entity.BrowseEvent;
import com.example.ecommerce.entity.Product;
import com.example.ecommerce.repository.BrowseEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Service
public class BrowseService {
    private static final Logger log = LoggerFactory.getLogger(BrowseService.class);

    private final BrowseEventRepository browseEventRepository;
    private final ProductService productService;
    private final CrossSiteClient crossSiteClient;

    @Value("${platform.url}")
    private String platformUrl;

    public BrowseService(BrowseEventRepository browseEventRepository, ProductService productService, CrossSiteClient crossSiteClient) {
        this.browseEventRepository = browseEventRepository;
        this.productService = productService;
        this.crossSiteClient = crossSiteClient;
    }

    @Transactional
    public BrowseEvent record(String platformUid, Long productId) {
        return record(platformUid, productId, "");
    }

    @Transactional
    public BrowseEvent record(String platformUid, Long productId, String token) {
        Product product = productService.get(productId);

        BrowseEvent event = new BrowseEvent();
        event.setPlatformUid(platformUid);
        event.setProductId(productId);
        event.setCategory(product.getCategory());
        event.setTags(product.getTags());
        browseEventRepository.save(event);

        BrowseReportRequest report = new BrowseReportRequest();
        report.setPlatformUid(platformUid);
        report.setProductId(productId);
        report.setCategory(product.getCategory());
        report.setTags(parseTags(product.getTags()));
        report.setTimestamp(System.currentTimeMillis());

        try {
            String url = platformUrl + "/api/events/browse";
            if (token != null && !token.isBlank()) {
                url += "?token=" + java.net.URLEncoder.encode(token, java.nio.charset.StandardCharsets.UTF_8);
            }
            ResponseEntity<String> resp = crossSiteClient.post(url, report, String.class);
            if (resp.getStatusCode().is2xxSuccessful()) {
                event.setSynced(true);
                browseEventRepository.save(event);
            }
        } catch (Exception e) {
            // 平台暂不可用时保留本地事件，后续可补报
            log.warn("上报浏览行为到平台失败: {}", e.getMessage());
        }
        return event;
    }

    private List<String> parseTags(String tags) {
        if (tags == null || tags.isBlank()) return List.of();
        return Arrays.stream(tags.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    public List<BrowseEvent> history(String platformUid) {
        return browseEventRepository.findByPlatformUidOrderByCreatedAtDesc(platformUid);
    }

    /** 分页浏览历史：page<0 视为 0；size 限定 1..100 */
    public Map<String, Object> historyPage(String platformUid, int page, int size) {
        List<BrowseEvent> all = history(platformUid);
        int p = Math.max(0, page);
        int s = Math.max(1, Math.min(size, 100));
        int from = Math.min(p * s, all.size());
        int to = Math.min(from + s, all.size());
        Map<String, Object> result = new java.util.LinkedHashMap<>();
        result.put("content", all.subList(from, to));
        result.put("total", all.size());
        result.put("page", p);
        result.put("size", s);
        return result;
    }
}
