package com.example.newsmedia.config;

import com.example.newsmedia.entity.AdSlot;
import com.example.newsmedia.repository.AdSlotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;

/** 广告位登记同步：媒体站创建/修改广告位或启动后，经 HMAC 签名调用平台 /api/media/slots/sync。 */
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
            if (!sync(slot)) log.warn("启动同步广告位失败，等待下次启动/更新重试: {}", slot.getPlatformSlotId());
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
            return resp.getStatusCode().is2xxSuccessful();
        } catch (Exception e) {
            log.warn("同步广告位到平台失败(slotKey={}): {}", slot.getPlatformSlotId(), e.getMessage());
            return false;
        }
    }
}
