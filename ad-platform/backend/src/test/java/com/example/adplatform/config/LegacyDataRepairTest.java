package com.example.adplatform.config;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LegacyDataRepairTest {
    @Test
    void backfillsNullLegacyAdVersions() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.update("update ad set version = 0 where version is null")).thenReturn(3);

        new LegacyDataRepair(jdbcTemplate).repair();

        verify(jdbcTemplate).update("update ad set version = 0 where version is null");
    }
}
