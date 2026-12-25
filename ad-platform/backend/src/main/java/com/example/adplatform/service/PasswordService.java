package com.example.adplatform.service;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 密码哈希服务：新密码一律 BCrypt 存储；旧库明文密码在登录成功后自动升级。
 */
@Component
public class PasswordService {
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    public String hash(String raw) {
        return encoder.encode(raw == null ? "" : raw);
    }

    public boolean isHashed(String stored) {
        return stored != null && (stored.startsWith("$2a$") || stored.startsWith("$2b$") || stored.startsWith("$2y$"));
    }

    /** 校验密码；旧明文返回 matches=true 且 upgrade=true，由调用方落库升级。 */
    public CheckResult check(String raw, String stored) {
        if (stored == null) return new CheckResult(false, false);
        if (isHashed(stored)) {
            return new CheckResult(encoder.matches(raw == null ? "" : raw, stored), false);
        }
        boolean ok = stored.equals(raw);
        return new CheckResult(ok, ok);
    }

    public record CheckResult(boolean matches, boolean needsUpgrade) {}
}
