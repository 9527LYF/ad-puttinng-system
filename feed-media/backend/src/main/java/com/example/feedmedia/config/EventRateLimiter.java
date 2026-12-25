package com.example.feedmedia.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** 轻量固定窗口限流：按登录用户 + 广告 + 事件类型限制每分钟上报次数。 */
@Component
public class EventRateLimiter {
    @Value("${events.rate-limit-per-minute:120}")
    private int limitPerMinute;

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public boolean allow(String key) {
        if (limitPerMinute <= 0) return true;
        long now = System.currentTimeMillis();
        Window w = windows.computeIfAbsent(key, k -> new Window(now));
        synchronized (w) {
            if (now - w.start >= 60_000L) {
                w.start = now;
                w.count.set(0);
            }
            return w.count.incrementAndGet() <= limitPerMinute;
        }
    }

    private static final class Window {
        long start;
        final AtomicInteger count = new AtomicInteger();
        Window(long start) { this.start = start; }
    }
}
