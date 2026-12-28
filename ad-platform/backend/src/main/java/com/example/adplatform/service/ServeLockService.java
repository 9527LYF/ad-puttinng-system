package com.example.adplatform.service;

import com.example.adplatform.repository.ServeUserLockRepository;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;

/**
 * 在当前事务内获取消费者级行锁。PostgreSQL 使用 ON CONFLICT DO UPDATE，
 * H2 测试库使用 MERGE KEY，两条语句都会持有该行排他锁直到事务结束。
 */
@Service
public class ServeLockService {
    private final ServeUserLockRepository repository;
    private final boolean h2;

    public ServeLockService(ServeUserLockRepository repository, DataSource dataSource) {
        this.repository = repository;
        try (Connection connection = dataSource.getConnection()) {
            String product = connection.getMetaData().getDatabaseProductName();
            this.h2 = product != null && product.toLowerCase(Locale.ROOT).contains("h2");
        } catch (SQLException e) {
            throw new IllegalStateException("无法识别数据库类型", e);
        }
    }

    public void acquire(String uid) {
        if (uid == null || uid.isBlank() || uid.length() > 255) {
            throw new IllegalArgumentException("uid 无效");
        }
        if (h2) {
            repository.acquireH2(uid);
        } else {
            repository.acquirePostgres(uid);
        }
    }
}
