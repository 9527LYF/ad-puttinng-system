package com.example.adplatform.config;

import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.Member;
import com.example.adplatform.entity.PlatformSlot;
import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.MemberRepository;
import com.example.adplatform.repository.PlatformSlotRepository;
import com.example.adplatform.repository.PlatformUserRepository;
import com.example.adplatform.service.PasswordService;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class SeedData {
    private static final String EARPHONE_SEED_TITLE = "无线耳机 音质之选";
    private static final String EARPHONE_OLD_CREATIVE = "/products/real/gadget-03.jpg";
    private static final String EARPHONE_CREATIVE = "/products/3-earbuds.jpg";
    private static final String WATCH_SEED_TITLE = "NOVA 智能运动手表 健康监测";

    private final MemberRepository memberRepository;
    private final AdRepository adRepository;
    private final PlatformUserRepository userRepository;
    private final PlatformSlotRepository platformSlotRepository;
    private final PasswordService passwordService;

    @Value("${platform.members.ecommerce.api-key}")
    private String ecommerceApiKey;
    @Value("${platform.members.ecommerce.secret}")
    private String ecommerceSecret;
    @Value("${platform.members.news.api-key}")
    private String newsApiKey;
    @Value("${platform.members.news.secret}")
    private String newsSecret;
    @Value("${platform.members.feed.api-key}")
    private String feedApiKey;
    @Value("${platform.members.feed.secret}")
    private String feedSecret;
    @Value("${platform.service-account.ecommerce.username:}")
    private String serviceUsername;
    @Value("${platform.service-account.ecommerce.password:}")
    private String servicePassword;

    public SeedData(MemberRepository memberRepository, AdRepository adRepository, PlatformUserRepository userRepository,
                    PlatformSlotRepository platformSlotRepository, PasswordService passwordService) {
        this.memberRepository = memberRepository;
        this.adRepository = adRepository;
        this.userRepository = userRepository;
        this.platformSlotRepository = platformSlotRepository;
        this.passwordService = passwordService;
    }

    @PostConstruct
    public void init() {
        if (memberRepository.count() == 0) {
            memberRepository.saveAll(List.of(
                new Member("精选商城", "ECOMMERCE", ecommerceApiKey, ecommerceSecret),
                new Member("新闻头条", "MEDIA", newsApiKey, newsSecret),
                new Member("微光信息流", "MEDIA", feedApiKey, feedSecret)
            ));
        }
        if (userRepository.count() == 0) {
            userRepository.saveAll(List.of(
                new PlatformUser("admin", passwordService.hash("123456"), "ADMIN", null),
                new PlatformUser("advertiser", passwordService.hash("123456"), "ADVERTISER", 1L),
                new PlatformUser("provider", passwordService.hash("123456"), "SLOT_PROVIDER", 2L)
            ));
        }
        // 第三轮：电商商家登录账号（与 精选商城 memberId=1 绑定）。只补缺，不覆盖已有用户。
        if (userRepository.findByUsername("merchant").isEmpty()) {
            userRepository.save(new PlatformUser("merchant", passwordService.hash("123456"), "ADVERTISER", 1L));
        }
        // 微光信息流媒体主账号（memberId=3）：结算中心只显示微光归属的点击/结算
        if (userRepository.findByUsername("provider_feed").isEmpty()) {
            userRepository.save(new PlatformUser("provider_feed", passwordService.hash("123456"), "SLOT_PROVIDER", 3L));
        }
        // 电商后台专用服务账号（环境变量配置；不存在时按环境变量创建）
        if (serviceUsername != null && !serviceUsername.isBlank()
            && servicePassword != null && !servicePassword.isBlank()
            && userRepository.findByUsername(serviceUsername).isEmpty()) {
            userRepository.save(new PlatformUser(serviceUsername, passwordService.hash(servicePassword),
                "ADVERTISER", 1L));
        }
        // 第四阶段 4A：平台登记媒体广告位（归属只来自 MEDIA 会员，不写死请求体）
        if (platformSlotRepository.findBySlotKey("news-banner-1").isEmpty()) {
            PlatformSlot seeded = new PlatformSlot("news-banner-1", 2L, "首页顶部横幅", "728x90", true);
            seeded.setPlacement("home-top");
            platformSlotRepository.save(seeded);
        }
        if (platformSlotRepository.findBySlotKey("feed-card-1").isEmpty()) {
            PlatformSlot seeded = new PlatformSlot("feed-card-1", 3L, "信息流原生卡片", "feed-native", true);
            seeded.setPlacement("feed-inline");
            platformSlotRepository.save(seeded);
        }
        if (platformSlotRepository.findBySlotKey("feed-spot-1").isEmpty()) {
            PlatformSlot seeded = new PlatformSlot("feed-spot-1", 3L, "发现页故事栏小广告", "320x120", true);
            seeded.setPlacement("feed-spot");
            platformSlotRepository.save(seeded);
        }
        // 第四阶段验收反馈：为已存在但未绑定版位的 seed 广告位补真实版位（只补 null）
        platformSlotRepository.findBySlotKey("news-banner-1").ifPresent(s -> {
            if (s.getPlacement() == null) { s.setPlacement("home-top"); platformSlotRepository.save(s); }
        });
        platformSlotRepository.findBySlotKey("feed-card-1").ifPresent(s -> {
            if (s.getPlacement() == null) { s.setPlacement("feed-inline"); platformSlotRepository.save(s); }
        });
        platformSlotRepository.findBySlotKey("feed-spot-1").ifPresent(s -> {
            if (s.getPlacement() == null) { s.setPlacement("feed-spot"); platformSlotRepository.save(s); }
        });
        if (adRepository.count() == 0) {
            adRepository.saveAll(List.of(
                ad("旗舰手机 Pro 限时特惠", "手机,数码,拍照", "CPC", 1000.0, 2.0,
                   "/products/real/gadget-01.jpg"),
                ad("轻薄笔记本 开学季", "电脑,数码,办公", "CPM", 800.0, 20.0,
                   "/products/real/gadget-02.jpg"),
                ad(EARPHONE_SEED_TITLE, "耳机,数码,音乐", "CPC", 600.0, 1.5,
                   EARPHONE_CREATIVE),
                ad("手冲咖啡豆 新鲜烘焙", "咖啡,食品,饮品", "CPM", 300.0, 15.0,
                   "/products/real/food-03.jpg"),
                ad("户外登山包 探险必备", "户外,运动,旅行", "CPC", 500.0, 1.0,
                   "/products/real/outdoor-03.jpg"),
                ad("精选好书 文学经典", "文学,图书,阅读", "CPM", 200.0, 10.0,
                   "/products/real/books-01.jpg")
            ));
        } else {
            // 只升级旧的文字 SVG 横幅广告；用户上传的真实素材一律保留，不覆盖。
            for (Ad existing : adRepository.findAll()) {
                String url = existing.getCreativeUrl();
                boolean dirty = false;
                if (url != null && url.startsWith("data:image/svg+xml")) {
                    existing.setCreativeUrl(creativeFor(existing.getTitle(), existing.getId()));
                    dirty = true;
                } else if (EARPHONE_SEED_TITLE.equals(existing.getTitle())
                        && EARPHONE_OLD_CREATIVE.equals(url)) {
                    // 4A 素材替换时把无线耳机误配成了有线头戴耳机图；仅修正这条种子广告，保留用户上传素材
                    existing.setCreativeUrl(EARPHONE_CREATIVE);
                    dirty = true;
                }
                if (dirty) adRepository.save(existing);
            }
        }
        // 新用户引导标签必须至少有可投广告覆盖：补齐 手表 / 健康 两个标签的种子广告。
        ensureSeedAd(WATCH_SEED_TITLE, "手表,健康,运动", "CPC", 500.0, 1.8,
            "/products/real/gadget-04.jpg");
    }

    private void ensureSeedAd(String title, String tags, String billing, Double budget,
                              Double bidPrice, String creativeUrl) {
        boolean exists = adRepository.findAll().stream()
            .anyMatch(a -> title.equals(a.getTitle()) && Long.valueOf(1L).equals(a.getMemberId()));
        if (!exists) {
            adRepository.save(ad(title, tags, billing, budget, bidPrice, creativeUrl));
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

    private String creativeFor(String title, Long id) {
        String t = title == null ? "" : title;
        if (t.contains("手机")) return "/products/real/gadget-01.jpg";
        if (t.contains("笔记本") || t.contains("电脑")) return "/products/real/gadget-02.jpg";
        if (t.contains("耳机")) return EARPHONE_CREATIVE;
        if (t.contains("手表") || t.contains("健康")) return "/products/real/gadget-04.jpg";
        if (t.contains("咖啡") || t.contains("食品")) return "/products/real/food-03.jpg";
        if (t.contains("户外") || t.contains("登山")) return "/products/real/outdoor-03.jpg";
        if (t.contains("书") || t.contains("阅读")) return "/products/real/books-01.jpg";
        String[] all = {
            "/products/real/gadget-01.jpg", "/products/real/gadget-02.jpg", "/products/real/gadget-03.jpg",
            "/products/real/food-03.jpg", "/products/real/outdoor-03.jpg", "/products/real/books-01.jpg"
        };
        int idx = id == null ? 0 : (int) Math.floorMod(id, all.length);
        return all[idx];
    }
}
