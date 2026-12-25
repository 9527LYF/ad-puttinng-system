package com.example.newsmedia.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
public class SecretConfigValidator {
    private static final Set<String> KNOWN_DEMO = Set.of(
        "ecommerce-secret", "newsmedia-secret", "feedmedia-secret", "platform-secret", "adplatform-secret");

    private final Environment environment;

    @Value("${site.api.secret:}")
    private String siteSecret;

    public SecretConfigValidator(Environment environment) { this.environment = environment; }

    @PostConstruct
    public void validate() {
        if (environment.acceptsProfiles(Profiles.of("dev"))) return;
        if (siteSecret.isBlank() || KNOWN_DEMO.contains(siteSecret)) {
            throw new IllegalStateException("生产环境必须通过 SITE_API_SECRET 注入非默认站点密钥");
        }
    }
}
