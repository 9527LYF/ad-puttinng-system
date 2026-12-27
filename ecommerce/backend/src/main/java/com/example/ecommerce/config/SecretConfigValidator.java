package com.example.ecommerce.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Set;

/** 生产 profile 禁止使用仓库演示/占位默认密钥，未注入强随机密钥时启动失败。 */
@Component
public class SecretConfigValidator {
    private static final Set<String> KNOWN_DEMO = Set.of(
        "ecommerce-secret", "newsmedia-secret", "feedmedia-secret", "platform-secret", "adplatform-secret");
    private static final int MIN_SECRET_LENGTH = 32;

    private final Environment environment;

    @Value("${site.api.key:}")
    private String siteApiKey;

    @Value("${site.api.secret:}")
    private String siteSecret;

    public SecretConfigValidator(Environment environment) { this.environment = environment; }

    @PostConstruct
    public void validate() {
        if (environment.acceptsProfiles(Profiles.of("dev"))) return;
        if (siteSecret == null || siteSecret.isBlank()
            || siteSecret.length() < MIN_SECRET_LENGTH
            || siteSecret.toLowerCase(Locale.ROOT).contains("change-me")
            || KNOWN_DEMO.contains(siteSecret)
            || (siteApiKey != null && !siteApiKey.isBlank() && siteSecret.equals(siteApiKey))) {
            throw new IllegalStateException(
                "生产环境必须通过 SITE_API_SECRET 注入至少 " + MIN_SECRET_LENGTH
                    + " 位的随机密钥（禁止使用 change-me 占位值、演示密钥、与 API Key 相同的值）");
        }
    }
}
