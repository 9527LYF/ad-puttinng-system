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
 * token 格式：C.<platformUid>.<timestampMillis>.<hmacSha256>
 * 语义：等价于真实广告平台的"确定性匹配（登录账号打通）"——用户不必在每站手填 uid。
 */
@Service
public class IdentityService {
    private final ConsumerUserRepository userRepository;

    @Value("${identity.secret:ad-system-demo-secret}")
    private String secret;

    private static final long VALID_MS = 7L * 24 * 60 * 60 * 1000;

    public IdentityService(ConsumerUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional
    public String register(String username, String password) {
        if (username == null || username.isBlank() || password == null || password.isBlank()) {
            throw new IllegalArgumentException("账号和密码不能为空");
        }
        if (userRepository.findByUsername(username).isPresent()) {
            throw new IllegalArgumentException("账号已存在");
        }
        // platformUid 用序号递增，形如 U001，避免与演示 uid 冲突且保证唯一
        long n = userRepository.count() + 1;
        String uid = "U" + String.format("%03d", n);
        while (userRepository.findByPlatformUid(uid).isPresent()) {
            uid = "U" + String.format("%03d", ++n);
        }
        userRepository.save(new ConsumerUser(username, password, uid));
        return sign(uid);
    }

    @Transactional
    public String login(String username, String password) {
        ConsumerUser user = userRepository.findByUsername(username)
            .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        if (!user.getPassword().equals(password)) {
            throw new IllegalArgumentException("密码错误");
        }
        return sign(user.getPlatformUid());
    }

    /** 验签并解析出 platformUid；无效返回 null */
    public String resolveUid(String token) {
        if (token == null || token.isBlank()) return null;
        String[] parts = token.split("\\.");
        if (parts.length != 4 || !"C".equals(parts[0])) return null;
        String uid = parts[1];
        String ts = parts[2];
        String sig = parts[3];
        try {
            long t = Long.parseLong(ts);
            if (System.currentTimeMillis() - t > VALID_MS || t - System.currentTimeMillis() > 60000L) return null;
        } catch (NumberFormatException e) {
            return null;
        }
        String expected = hmac(uid + "." + ts);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), sig.getBytes(StandardCharsets.UTF_8))) return null;
        // 确认该 uid 确实是已注册用户
        if (userRepository.findByPlatformUid(uid).isEmpty()) return null;
        return uid;
    }

    private String sign(String uid) {
        String ts = String.valueOf(System.currentTimeMillis());
        return "C." + uid + "." + ts + "." + hmac(uid + "." + ts);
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

    /** 列出所有注册用户（账号名 + uid），供管理后台下拉展示 */
    public java.util.List<java.util.Map<String, String>> listUsers() {
        return userRepository.findAll().stream()
            .map(u -> java.util.Map.of("username", u.getUsername(), "uid", u.getPlatformUid()))
            .toList();
    }

    /** 根据 uid 查账号名 */
    public String usernameOfUid(String uid) {
        return userRepository.findByPlatformUid(uid).map(ConsumerUser::getUsername).orElse(uid);
    }
}
