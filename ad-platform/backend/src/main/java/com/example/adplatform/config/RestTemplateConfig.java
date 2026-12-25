package com.example.adplatform.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Configuration
public class RestTemplateConfig {
    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder,
                                     @Value("${http.connect-timeout-ms:2000}") long connectMs,
                                     @Value("${http.read-timeout-ms:5000}") long readMs) {
        return builder
            .setConnectTimeout(Duration.ofMillis(connectMs))
            .setReadTimeout(Duration.ofMillis(readMs))
            .build();
    }
}
