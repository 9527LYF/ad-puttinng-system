package com.example.adplatform.config;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.Member;
import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.MemberRepository;
import com.example.adplatform.repository.PlatformUserRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.util.List;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Component
public class SeedData {
    private final MemberRepository memberRepository;
    private final AdRepository adRepository;
    private final PlatformUserRepository userRepository;

    public SeedData(MemberRepository memberRepository, AdRepository adRepository, PlatformUserRepository userRepository) {
        this.memberRepository = memberRepository;
        this.adRepository = adRepository;
        this.userRepository = userRepository;
    }

    @PostConstruct
    public void init() {
        if (memberRepository.count() == 0) {
            memberRepository.saveAll(List.of(
                new Member("精选商城", "ECOMMERCE", "ecommerce-key", "ecommerce-secret"),
                new Member("新闻头条", "MEDIA", "newsmedia-key", "newsmedia-secret"),
                new Member("微光信息流", "MEDIA", "feedmedia-key", "feedmedia-secret")
            ));
        }
        if (userRepository.count() == 0) {
            userRepository.saveAll(List.of(
                new PlatformUser("admin", "123456", "ADMIN", null),
                new PlatformUser("advertiser", "123456", "ADVERTISER", 1L),
                new PlatformUser("provider", "123456", "SLOT_PROVIDER", 2L)
            ));
        }
        // 第三轮：电商商家登录账号（与 精选商城 memberId=1 绑定）。只补缺，不覆盖已有用户。
        if (userRepository.findByUsername("merchant").isEmpty()) {
            userRepository.save(new PlatformUser("merchant", "123456", "ADVERTISER", 1L));
        }
        // 微光信息流媒体主账号（memberId=3）：结算中心只显示微光归属的点击/结算
        if (userRepository.findByUsername("provider_feed").isEmpty()) {
            userRepository.save(new PlatformUser("provider_feed", "123456", "SLOT_PROVIDER", 3L));
        }
        if (adRepository.count() == 0) {
            adRepository.saveAll(List.of(
                ad("旗舰手机 Pro 限时特惠", "手机,数码,拍照", "CPC", 1000.0, 2.0,
                   "data:image/svg+xml;charset=utf-8," + svg("手机特惠", "#1677ff")),
                ad("轻薄笔记本 开学季", "电脑,数码,办公", "CPM", 800.0, 20.0,
                   "data:image/svg+xml;charset=utf-8," + svg("笔记本特惠", "#52c41a")),
                ad("无线耳机 音质之选", "耳机,数码,音乐", "CPC", 600.0, 1.5,
                   "data:image/svg+xml;charset=utf-8," + svg("耳机特惠", "#722ed1")),
                ad("手冲咖啡豆 新鲜烘焙", "咖啡,食品,饮品", "CPM", 300.0, 15.0,
                   "data:image/svg+xml;charset=utf-8," + svg("咖啡特惠", "#fa8c16")),
                ad("户外登山包 探险必备", "户外,运动,旅行", "CPC", 500.0, 1.0,
                   "data:image/svg+xml;charset=utf-8," + svg("户外特惠", "#13c2c2")),
                ad("精选好书 文学经典", "文学,图书,阅读", "CPM", 200.0, 10.0,
                   "data:image/svg+xml;charset=utf-8," + svg("图书特惠", "#eb2f96"))
            ));
        }
    }

    private Ad ad(String title, String tags, String billing, Double budget, Double bidPrice, String creativeUrl) {
        Ad ad = new Ad();
        ad.setTitle(title);
        ad.setTargetTags(tags);
        ad.setBillingType(billing);
        ad.setBudget(budget);
        ad.setBidPrice(bidPrice);
        ad.setCreativeUrl(creativeUrl);
        ad.setStatus("APPROVED");
        ad.setMemberId(1L);
        return ad;
    }

    private String svg(String text, String color) {
        String raw = "<svg xmlns='http://www.w3.org/2000/svg' width='600' height='120'><rect width='100%' height='100%' fill='"
            + color + "'/><text x='50%' y='55%' fill='white' font-size='36' text-anchor='middle' dominant-baseline='middle'>"
            + text + "</text></svg>";
        // data URL 中 # 是片段标识符、< > 空格等也需编码，整体 URL 编码最稳妥；空格用 %20 而非 +
        return URLEncoder.encode(raw, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
