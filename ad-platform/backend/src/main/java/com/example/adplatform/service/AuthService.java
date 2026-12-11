package com.example.adplatform.service;

import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.repository.PlatformUserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class AuthService {
    private final PlatformUserRepository userRepository;

    public AuthService(PlatformUserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional
    public PlatformUser login(String username, String password) {
        PlatformUser user = userRepository.findByUsername(username)
            .orElseThrow(() -> new IllegalArgumentException("用户不存在"));
        if (!user.getPassword().equals(password)) {
            throw new IllegalArgumentException("密码错误");
        }
        user.setToken(UUID.randomUUID().toString());
        return userRepository.save(user);
    }

    public PlatformUser requireRole(String token, String... allowedRoles) {
        if (token == null || token.isBlank()) return null;
        Optional<PlatformUser> found = userRepository.findByToken(token);
        if (found.isEmpty()) return null;
        PlatformUser user = found.get();
        for (String role : allowedRoles) {
            if (role.equals(user.getRole())) return user;
        }
        return null;
    }
}
