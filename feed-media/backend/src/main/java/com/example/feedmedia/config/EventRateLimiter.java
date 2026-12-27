package com.example.feedmedia.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** 轻量固定窗口限流：按登录用户 + 广告 + 事件类型限制每分钟上报次数。 */
@Component
public class EventRateLimiter {
    private static final long WINDOW_MS = 60_000L;
    private static final long STALE_WINDOW_MS = 120_000L;
    private static final long CLEANUP_INTERVAL_MS = 60_000L;
    private static final int CLEANUP_SIZE_THRESHOLD = 2_000;

    @Value("${events.rate-limit-per-minute:120}")
    private int limitPerMinute;

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private volatile long lastCleanupAt = 0L;

    public boolean allow(String key) {
        if (limitPerMinute <= 0) return true;
        long now = System.currentTimeMillis();
        cleanup(now);
        Window w = windows.computeIfAbsent(key, k -> new Window(now));
        synchronized (w) {
            if (now - w.start >= WINDOW_MS) {
                w.start = now;
                w.count.set(0);
            }
            return w.count.incrementAndGet() <= limitPerMinute;
        }
    }

    private void cleanup(long now) {
        if (now - lastCleanupAt < CLEANUP_INTERVAL_MS && windows.size() < CLEANUP_SIZE_THRESHOLD) return;
        lastCleanupAt = now;
        windows.entrySet().removeIf(entry -> now - entry.getValue().start >= STALE_WINDOW_MS);
    }

    private static final class Window {
        volatile long start;
        final AtomicInteger count = new AtomicInteger();
        Window(long start) { this.start = start; }
    }
}
