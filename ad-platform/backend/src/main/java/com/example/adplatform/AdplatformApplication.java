package com.example.adplatform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class AdplatformApplication {
    public static void main(String[] args) {
        // 容器默认 UTC；LocalDateTime 没有时区信息，统一按北京时间落库，避免页面显示少 8 小时
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Shanghai"));
        SpringApplication.run(AdplatformApplication.class, args);
    }
}
