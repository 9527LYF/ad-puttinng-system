package com.example.adplatform.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.DependsOn;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 修复历史库中 @Version 列为 NULL 的旧广告行。
 * 必须晚于 Hibernate 的 ddl-auto 建列/补列执行，并早于 SeedData 保存实体。
 */
@Component("legacyDataRepair")
@DependsOn("entityManagerFactory")
public class LegacyDataRepair {
    private static final Logger log = LoggerFactory.getLogger(LegacyDataRepair.class);

    private final JdbcTemplate jdbcTemplate;

    public LegacyDataRepair(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostConstruct
    public void repair() {
        int updated = jdbcTemplate.update("update ad set version = 0 where version is null");
        if (updated > 0) {
            log.info("已回填 {} 条历史广告的 version=0", updated);
        }
    }
}
