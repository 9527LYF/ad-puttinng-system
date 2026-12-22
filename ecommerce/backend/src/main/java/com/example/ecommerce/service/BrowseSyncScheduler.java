package com.example.ecommerce.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 4C：每 60 秒扫描 synced=false 的浏览事件并向平台补报。 */
@Component
public class BrowseSyncScheduler {
    private static final Logger log = LoggerFactory.getLogger(BrowseSyncScheduler.class);
    private final BrowseService browseService;

    public BrowseSyncScheduler(BrowseService browseService) {
        this.browseService = browseService;
    }

    @Scheduled(fixedDelayString = "${browse.sync.retry-ms:60000}")
    public void retryFailedBrowse() {
        try {
            int synced = browseService.retryUnsynced();
            if (synced > 0) log.info("浏览事件补报成功 {} 条", synced);
        } catch (Exception e) {
            log.warn("浏览事件补报扫描失败: {}", e.getMessage());
        }
    }
}
