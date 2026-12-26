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

import java.time.LocalDateTime;
import java.time.ZoneId;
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

    private static final int DEFAULT_MAX_SYNC_ATTEMPTS = 10;

    @org.springframework.beans.factory.annotation.Value("${browse.sync.max-attempts:10}")
    private int maxSyncAttempts;

    public BrowseEvent record(String platformUid, Long productId) {
        return record(platformUid, productId, "");
    }

    public BrowseEvent record(String platformUid, Long productId, String token) {
        Product product = productService.get(productId);

        BrowseEvent event = new BrowseEvent();
        event.setPlatformUid(platformUid);
        event.setProductId(productId);
        event.setCategory(product.getCategory());
        event.setTags(product.getTags());
        browseEventRepository.save(event);

        // 首次上报也带稳定 requestId；失败只记录尝试状态，不阻断本地浏览
        boolean synced = sendReport(buildReport(event), token);
        event.setSyncAttempts(attemptCount(event) + 1);
        event.setLastSyncAttemptAt(LocalDateTime.now());
        if (synced) event.setSynced(true);
        browseEventRepository.save(event);
        return event;
    }

    /**
     * 4C 补报：只扫 synced=false 的事件；每次都用 event 的 platformUid（不保存/不使用用户 token），
     * requestId 固定为 shop-browse-<eventId>，平台据此幂等去重。成功置 synced=true 后不再被扫到。
     */
    public int retryUnsynced() {
        int success = 0;
        int max = maxSyncAttempts <= 0 ? DEFAULT_MAX_SYNC_ATTEMPTS : maxSyncAttempts;
        // 查询层直接排除已达上限的失败事件，否则 100 条“死事件”会永远占满扫描窗口，新事件得不到补报
        List<BrowseEvent> pending = browseEventRepository.findRetryable(max, org.springframework.data.domain.PageRequest.of(0, 100));
        for (BrowseEvent event : pending) {
            if (retryEvent(event)) success++;
        }
        return success;
    }

    private boolean retryEvent(BrowseEvent event) {
        try {
            boolean synced = sendReport(buildReport(event), "");
            event.setSyncAttempts(attemptCount(event) + 1);
            event.setLastSyncAttemptAt(LocalDateTime.now());
            if (synced) event.setSynced(true);
            browseEventRepository.save(event);
            return synced;
        } catch (Exception e) {
            log.warn("浏览事件补报处理失败 eventId={}: {}", event.getId(), e.getMessage());
            return false;
        }
    }

    private int attemptCount(BrowseEvent event) {
        return event.getSyncAttempts() == null ? 0 : event.getSyncAttempts();
    }

    private BrowseReportRequest buildReport(BrowseEvent event) {
        BrowseReportRequest report = new BrowseReportRequest();
        report.setPlatformUid(event.getPlatformUid());
        report.setProductId(event.getProductId());
        report.setCategory(event.getCategory());
        report.setTags(parseTags(event.getTags()));
        long timestamp = event.getCreatedAt() == null ? System.currentTimeMillis()
            : event.getCreatedAt().atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        report.setTimestamp(timestamp);
        report.setRequestId("shop-browse-" + event.getId());
        return report;
    }

    private boolean sendReport(BrowseReportRequest report, String token) {
        try {
            report.setToken(token == null || token.isBlank() ? null : token);
            String url = platformUrl + "/api/events/browse";
            ResponseEntity<String> resp = crossSiteClient.post(url, report, String.class);
            return resp.getStatusCode().is2xxSuccessful();
        } catch (Exception e) {
            // 平台暂不可用时保留本地事件，后续由 @Scheduled 补报
            log.warn("上报浏览行为到平台失败(requestId={}): {}", report.getRequestId(), e.getMessage());
            return false;
        }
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
