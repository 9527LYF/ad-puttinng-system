package com.example.adplatform.service;

import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.repository.PlatformUserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Service
public class AuthService {
    private final PlatformUserRepository userRepository;
    private final PasswordService passwordService;

    @Value("${auth.token-ttl-hours:24}")
    private long tokenTtlHours;

    public AuthService(PlatformUserRepository userRepository, PasswordService passwordService) {
        this.userRepository = userRepository;
        this.passwordService = passwordService;
    }

    @Transactional
    public PlatformUser login(String username, String password) {
        PlatformUser user = userRepository.findByUsername(username)
            .orElseThrow(() -> new IllegalArgumentException("账号或密码错误"));
        PasswordService.CheckResult check = passwordService.check(password, user.getPassword());
        if (!check.matches()) {
            throw new IllegalArgumentException("账号或密码错误");
        }
        if (check.needsUpgrade()) {
            user.setPassword(passwordService.hash(password));
        }
        user.setToken(UUID.randomUUID().toString());
        user.setTokenExpiresAt(LocalDateTime.now().plusHours(tokenTtlHours));
        return userRepository.save(user);
    }

    public PlatformUser requireRole(String token, String... allowedRoles) {
        if (token == null || token.isBlank()) return null;
        Optional<PlatformUser> found = userRepository.findByToken(token);
        if (found.isEmpty()) return null;
        PlatformUser user = found.get();
        LocalDateTime expires = user.getTokenExpiresAt();
        if (expires != null && LocalDateTime.now().isAfter(expires)) return null;
        for (String role : allowedRoles) {
            if (role.equals(user.getRole())) return user;
        }
        return null;
    }

    @Transactional
    public void logout(String token) {
        if (token == null || token.isBlank()) return;
        userRepository.findByToken(token).ifPresent(user -> {
            user.setToken(null);
            user.setTokenExpiresAt(null);
            userRepository.save(user);
        });
    }
}
