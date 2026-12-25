package com.example.feedmedia.config;

import com.example.feedmedia.entity.AdSlot;
import com.example.feedmedia.repository.AdSlotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** 广告位登记同步：创建/修改/启动后调用平台签名接口；失败标记 pending 并由定时任务重试。 */
@Component
public class SlotPlatformSync {
    private static final Logger log = LoggerFactory.getLogger(SlotPlatformSync.class);
    private final AdSlotRepository slotRepository;
    private final CrossSiteClient crossSiteClient;

    @Value("${platform.url}")
    private String platformUrl;

    public SlotPlatformSync(AdSlotRepository slotRepository, CrossSiteClient crossSiteClient) {
        this.slotRepository = slotRepository;
        this.crossSiteClient = crossSiteClient;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void syncAllOnStartup() {
        for (AdSlot slot : slotRepository.findAll()) {
            sync(slot);
        }
    }

    @Scheduled(fixedDelayString = "${slot.sync.retry-ms:30000}")
    public void retryPending() {
        for (AdSlot slot : slotRepository.findBySyncPendingTrue()) {
            sync(slot);
        }
    }

    public boolean sync(AdSlot slot) {
        if (slot == null || slot.getPlatformSlotId() == null || slot.getPlatformSlotId().isBlank()) return false;
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("slotKey", slot.getPlatformSlotId());
        body.put("name", slot.getName());
        body.put("size", slot.getSize());
        body.put("placement", slot.getPlacement());
        body.put("enabled", !Boolean.FALSE.equals(slot.getEnabled()));
        try {
            ResponseEntity<Map> resp = crossSiteClient.post(platformUrl + "/api/media/slots/sync", body, Map.class);
            boolean ok = resp.getStatusCode().is2xxSuccessful();
            slot.setSyncPending(!ok);
            slot.setLastSyncError(ok ? null : "平台返回 " + resp.getStatusCode().value());
            slotRepository.save(slot);
            return ok;
        } catch (Exception e) {
            log.warn("同步广告位到平台失败(slotKey={}): {}", slot.getPlatformSlotId(), e.getMessage());
            slot.setSyncPending(true);
            String err = e.getMessage() == null ? "同步失败" : e.getMessage();
            slot.setLastSyncError(err.length() > 200 ? err.substring(0, 200) : err);
            slotRepository.save(slot);
            return false;
        }
    }
}
