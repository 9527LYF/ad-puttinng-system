package com.example.ecommerce.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 定时重试待提交广告并同步平台审核状态（不阻塞 GET 请求）。 */
@Component
public class AdSyncScheduler {
    private static final Logger log = LoggerFactory.getLogger(AdSyncScheduler.class);
    private final AdService adService;

    public AdSyncScheduler(AdService adService) {
        this.adService = adService;
    }

    @Scheduled(fixedDelayString = "${ads.sync.retry-ms:30000}")
    public void sync() {
        try {
            int retried = adService.retryPendingAds();
            int updated = adService.syncFromPlatform();
            if (retried > 0 || updated > 0) {
                log.info("广告同步完成：待提交重试成功 {} 条，平台状态更新 {} 条", retried, updated);
            }
        } catch (Exception e) {
            log.warn("广告定时同步失败: {}", e.getMessage());
        }
    }
}
