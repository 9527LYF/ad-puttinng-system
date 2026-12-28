package com.example.adplatform.service;

import com.example.adplatform.entity.ConsumerUser;
import com.example.adplatform.repository.ConsumerUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;

/**
 * 消费者身份中心：注册/登录签发签名 token，跨站请求用 token 识别同一用户。
 * 新 token 格式：C2.<platformUid>.<timestampMillis>.<tokenVersion>.<hmacSha256>
 * 兼容旧格式：C.<platformUid>.<timestampMillis>.<hmacSha256>（按 version=0 处理）。
 */
@Service
public class IdentityService {
    private final ConsumerUserRepository userRepository;
    private final PasswordService passwordService;

    @Value("${identity.secret}")
    private String secret;

    private static final long VALID_MS = 7L * 24 * 60 * 60 * 1000;
    private static final int MAX_USERNAME_LENGTH = 64;
    private static final int MAX_PASSWORD_BYTES = 72;

    public IdentityService(ConsumerUserRepository userRepository, PasswordService passwordService) {
        this.userRepository = userRepository;
        this.passwordService = passwordService;
    }

    private final Object registerLock = new Object();

    public String register(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new IllegalArgumentException("账号和密码不能为空");
        }
        username = username.trim();
        if (username.length() > MAX_USERNAME_LENGTH) {
            throw new IllegalArgumentException("账号不能超过 64 个字符");
        }
        if (password.length() < 6) {
            throw new IllegalArgumentException("密码至少 6 位");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException("密码过长（UTF-8 编码不能超过 72 字节）");
        }
        String hashed = passwordService.hash(password);
        synchronized (registerLock) {
            if (userRepository.findByUsername(username).isPresent()) {
                throw new IllegalArgumentException("账号已存在");
            }
            long n = userRepository.count() + 1;
            String uid = "U" + String.format("%03d", n);
            while (userRepository.findByPlatformUid(uid).isPresent()) {
                uid = "U" + String.format("%03d", ++n);
            }
            ConsumerUser saved = userRepository.saveAndFlush(
                new ConsumerUser(username, hashed, uid));
            return sign(saved.getPlatformUid(), saved.getTokenVersion());
        }
    }

    @Transactional
    public String login(String username, String password) {
        if (username == null || username.isBlank() || username.trim().length() > MAX_USERNAME_LENGTH
            || password == null || password.isEmpty()
            || password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw new IllegalArgumentException("账号或密码错误");
        }
        ConsumerUser user = userRepository.findByUsername(username.trim())
            .orElseThrow(() -> new IllegalArgumentException("账号或密码错误"));
        PasswordService.CheckResult check = passwordService.check(password, user.getPassword());
        if (!check.matches()) {
            throw new IllegalArgumentException("账号或密码错误");
        }
        if (check.needsUpgrade()) {
            user.setPassword(passwordService.hash(password));
            userRepository.save(user);
        }
        return sign(user.getPlatformUid(), user.getTokenVersion());
    }

    /** 验签并解析出 platformUid；无效/过期/已注销返回 null */
    public String resolveUid(String token) {
        if (token == null || token.isBlank()) return null;
        String[] parts = token.split("\\.");
        boolean legacy = parts.length == 4 && "C".equals(parts[0]);
        boolean v2 = parts.length == 5 && "C2".equals(parts[0]);
        if (!legacy && !v2) return null;
        String uid = parts[1];
        String ts = parts[2];
        String version = legacy ? "0" : parts[3];
        String sig = legacy ? parts[3] : parts[4];
        try {
            long t = Long.parseLong(ts);
            if (System.currentTimeMillis() - t > VALID_MS || t - System.currentTimeMillis() > 60000L) return null;
        } catch (NumberFormatException e) {
            return null;
        }
        String data = legacy ? uid + "." + ts : uid + "." + ts + "." + version;
        String expected = hmac(data);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), sig.getBytes(StandardCharsets.UTF_8))) return null;
        Optional<ConsumerUser> found = userRepository.findByPlatformUid(uid);
        if (found.isEmpty()) return null;
        int actualVersion = found.get().getTokenVersion();
        try {
            if (actualVersion != Integer.parseInt(version)) return null;
        } catch (NumberFormatException e) {
            return null;
        }
        return uid;
    }

    /** 注销：递增 tokenVersion，使该用户所有已签发 token 失效 */
    @Transactional
    public boolean logout(String token) {
        String uid = resolveUid(token);
        if (uid == null) return false;
        ConsumerUser user = userRepository.findByPlatformUid(uid).orElse(null);
        if (user == null) return false;
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        return true;
    }

    private String sign(String uid, int version) {
        String ts = String.valueOf(System.currentTimeMillis());
        String data = uid + "." + ts + "." + version;
        return "C2." + data + "." + hmac(data);
    }

    private String hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("签名失败", e);
        }
    }

    public java.util.List<java.util.Map<String, String>> listUsers() {
        return userRepository.findAll().stream()
            .map(u -> java.util.Map.of("username", u.getUsername(), "uid", u.getPlatformUid()))
            .toList();
    }

    public String usernameOfUid(String uid) {
        return userRepository.findByPlatformUid(uid).map(ConsumerUser::getUsername).orElse(uid);
    }
}
