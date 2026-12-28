package com.example.adplatform.service;

import org.springframework.stereotype.Service;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录失败锁定与注册限流。内存实现适用于当前单平台实例部署；
 * 多实例部署时应替换为 Redis/数据库共享计数。
 */
@Service
public class AuthThrottleService {
    private static final int MAX_LOGIN_FAILURES = 5;
    private static final long FAILURE_WINDOW_MS = 15L * 60 * 1000;
    private static final long LOCK_MS = 15L * 60 * 1000;
    private static final int MAX_REGISTRATIONS_PER_IP = 100;
    private static final long REGISTER_WINDOW_MS = 60L * 60 * 1000;
    private static final long CLEANUP_INTERVAL_MS = 60_000L;
    private static final int CLEANUP_SIZE_THRESHOLD = 5_000;

    private final ConcurrentHashMap<String, LoginState> loginStates = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Window> registerWindows = new ConcurrentHashMap<>();
    private volatile long lastCleanupAt = 0L;

    public long loginRetryAfterSeconds(String username) {
        long now = System.currentTimeMillis();
        cleanup(now);
        LoginState state = loginStates.get(loginKey(username));
        if (state == null) return 0;
        long until = state.lockedUntil > now ? state.lockedUntil : 0L;
        if (until == 0 && state.failures >= MAX_LOGIN_FAILURES) until = now + LOCK_MS;
        return until <= now ? 0 : Math.max(1, (until - now + 999) / 1000);
    }

    /**
     * 在真正校验密码前原子占用一次尝试额度，避免并发请求同时绕过五次失败限制。
     * @return 0 表示允许尝试；大于 0 为需等待的秒数
     */
    public long beginLoginAttempt(String username) {
        long now = System.currentTimeMillis();
        cleanup(now);
        long[] retryAfter = {0L};
        String key = loginKey(username);
        loginStates.compute(key, (k, old) -> {
            if (old != null && old.lockedUntil > now) {
                retryAfter[0] = Math.max(1, (old.lockedUntil - now + 999) / 1000);
                return old;
            }
            if (old == null || now - old.firstFailureAt > FAILURE_WINDOW_MS) {
                return new LoginState(1, now, 0L);
            }
            if (old.failures >= MAX_LOGIN_FAILURES) {
                long until = now + LOCK_MS;
                retryAfter[0] = Math.max(1, (LOCK_MS + 999) / 1000);
                return new LoginState(old.failures, old.firstFailureAt, until);
            }
            return new LoginState(old.failures + 1, old.firstFailureAt, old.lockedUntil);
        });
        return retryAfter[0];
    }

    public void recordLoginFailure(String username) {
        long now = System.currentTimeMillis();
        loginStates.compute(loginKey(username), (key, old) -> {
            if (old == null) return new LoginState(1, now, 0L);
            if (old.failures >= MAX_LOGIN_FAILURES) {
                return new LoginState(old.failures, old.firstFailureAt, now + LOCK_MS);
            }
            return old;
        });
    }

    public void recordLoginSuccess(String username) {
        loginStates.remove(loginKey(username));
    }

    public boolean tryAcquireRegistration(String ip) {
        long now = System.currentTimeMillis();
        cleanup(now);
        String key = normalizeIp(ip);
        Window updated = registerWindows.compute(key, (k, old) -> {
            if (old == null || now - old.start >= REGISTER_WINDOW_MS) {
                return new Window(now, 1);
            }
            return new Window(old.start, old.count + 1);
        });
        return updated.count <= MAX_REGISTRATIONS_PER_IP;
    }

    public long registrationRetryAfterSeconds(String ip) {
        long now = System.currentTimeMillis();
        Window window = registerWindows.get(normalizeIp(ip));
        if (window == null || window.count < MAX_REGISTRATIONS_PER_IP
            || now - window.start >= REGISTER_WINDOW_MS) {
            return 0;
        }
        return Math.max(1, (window.start + REGISTER_WINDOW_MS - now + 999) / 1000);
    }

    public static String clientIp(HttpServletRequest request) {
        if (request == null) return "unknown";
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) return realIp.trim();
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String remote = request.getRemoteAddr();
        return remote == null || remote.isBlank() ? "unknown" : remote;
    }

    public void resetForTests() {
        loginStates.clear();
        registerWindows.clear();
        lastCleanupAt = 0L;
    }

    private static String loginKey(String username) {
        String normalized = username == null ? "" : username.trim();
        if (normalized.length() > 64) normalized = normalized.substring(0, 64);
        return normalized;
    }

    private static String normalizeIp(String ip) {
        String value = ip == null ? "unknown" : ip.trim();
        if (value.isEmpty()) return "unknown";
        return value.length() > 64 ? value.substring(0, 64) : value;
    }

    private void cleanup(long now) {
        if (now - lastCleanupAt < CLEANUP_INTERVAL_MS
            && loginStates.size() < CLEANUP_SIZE_THRESHOLD
            && registerWindows.size() < CLEANUP_SIZE_THRESHOLD) {
            return;
        }
        lastCleanupAt = now;
        loginStates.entrySet().removeIf(entry -> {
            LoginState state = entry.getValue();
            return now - state.firstFailureAt > FAILURE_WINDOW_MS && now >= state.lockedUntil;
        });
        registerWindows.entrySet().removeIf(entry -> now - entry.getValue().start >= REGISTER_WINDOW_MS);
    }

    private record LoginState(int failures, long firstFailureAt, long lockedUntil) {}
    private record Window(long start, int count) {}
}
