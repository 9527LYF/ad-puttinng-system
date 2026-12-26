package com.example.adplatform.config;

import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.util.Set;

/** 生产 profile 禁止使用仓库演示默认密钥，未注入环境变量时启动失败。 */
@Component
public class SecretConfigValidator {
    private static final Set<String> KNOWN_DEMO = Set.of(
        "ecommerce-secret", "newsmedia-secret", "feedmedia-secret", "platform-secret", "adplatform-secret");
    /** 历史上写死在代码里的消费者 token 签名密钥，等同公开值，生产禁用 */
    private static final Set<String> KNOWN_DEMO_IDENTITY = Set.of(
        "ad-system-demo-secret", "dev-identity-secret-only");

    private final Environment environment;

    @Value("${site.api.secret:}")
    private String siteSecret;

    @Value("${identity.secret:}")
    private String identitySecret;

    public SecretConfigValidator(Environment environment) {
        this.environment = environment;
    }

    @PostConstruct
    public void validate() {
        if (environment.acceptsProfiles(Profiles.of("dev"))) return;
        if (siteSecret.isBlank() || KNOWN_DEMO.contains(siteSecret)) {
            throw new IllegalStateException("生产环境必须通过 SITE_API_SECRET 注入非默认站点密钥");
        }
        if (identitySecret.isBlank() || KNOWN_DEMO_IDENTITY.contains(identitySecret)) {
            throw new IllegalStateException("生产环境必须通过 IDENTITY_SECRET 注入消费者身份签名密钥");
        }
    }
}
