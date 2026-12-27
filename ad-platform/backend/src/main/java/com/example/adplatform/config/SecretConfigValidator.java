package com.example.adplatform.config;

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
    /** 历史上写死在代码里的消费者 token 签名密钥，等同公开值，生产禁用 */
    private static final Set<String> KNOWN_DEMO_IDENTITY = Set.of(
        "ad-system-demo-secret", "dev-identity-secret-only");
    private static final int MIN_SECRET_LENGTH = 32;
    private static final int MIN_PASSWORD_LENGTH = 12;

    private final Environment environment;

    @Value("${site.api.key:}")
    private String siteApiKey;

    @Value("${site.api.secret:}")
    private String siteSecret;

    @Value("${identity.secret:}")
    private String identitySecret;

    @Value("${platform.members.ecommerce.api-key:}")
    private String ecommerceApiKey;

    @Value("${platform.members.ecommerce.secret:}")
    private String ecommerceSecret;

    @Value("${platform.members.news.api-key:}")
    private String newsApiKey;

    @Value("${platform.members.news.secret:}")
    private String newsSecret;

    @Value("${platform.members.feed.api-key:}")
    private String feedApiKey;

    @Value("${platform.members.feed.secret:}")
    private String feedSecret;

    @Value("${platform.service-account.ecommerce.password:}")
    private String servicePassword;

    public SecretConfigValidator(Environment environment) {
        this.environment = environment;
    }

    @PostConstruct
    public void validate() {
        if (environment.acceptsProfiles(Profiles.of("dev"))) return;
        requireStrong("SITE_API_SECRET", siteSecret, siteApiKey);
        if (identitySecret == null || identitySecret.isBlank()
            || identitySecret.length() < MIN_SECRET_LENGTH
            || isPlaceholder(identitySecret)
            || KNOWN_DEMO_IDENTITY.contains(identitySecret)) {
            throw new IllegalStateException(
                "生产环境必须通过 IDENTITY_SECRET 注入至少 " + MIN_SECRET_LENGTH
                    + " 位的随机消费者身份签名密钥（禁止使用 change-me 占位值或历史演示密钥）");
        }
        requireStrong("ECOMMERCE_API_SECRET", ecommerceSecret, ecommerceApiKey);
        requireStrong("NEWS_API_SECRET", newsSecret, newsApiKey);
        requireStrong("FEED_API_SECRET", feedSecret, feedApiKey);
        if (servicePassword == null || servicePassword.isBlank()
            || servicePassword.length() < MIN_PASSWORD_LENGTH || isPlaceholder(servicePassword)) {
            throw new IllegalStateException(
                "生产环境必须通过 ECOMMERCE_SERVICE_PASSWORD 注入非占位且至少 " + MIN_PASSWORD_LENGTH + " 位的服务账号密码");
        }
    }

    private static void requireStrong(String name, String secret, String apiKey) {
        if (secret == null || secret.isBlank()
            || secret.length() < MIN_SECRET_LENGTH
            || isPlaceholder(secret)
            || KNOWN_DEMO.contains(secret)
            || (apiKey != null && !apiKey.isBlank() && secret.equals(apiKey))) {
            throw new IllegalStateException(
                "生产环境必须通过环境变量 " + name + " 注入至少 " + MIN_SECRET_LENGTH
                    + " 位的随机密钥（禁止使用 change-me 占位值、演示密钥、与 API Key 相同的值）");
        }
    }

    private static boolean isPlaceholder(String value) {
        return value.toLowerCase(Locale.ROOT).contains("change-me");
    }
}
