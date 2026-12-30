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
import org.springframework.context.annotation.DependsOn;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@DependsOn("legacyDataRepair")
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
        // 阶段7：已有数据库以 .env 为准同步三个内置会员的 API Key/Secret，密钥轮换后无需手工 SQL
        syncSeedMember(1L, "精选商城", "ECOMMERCE", ecommerceApiKey, ecommerceSecret);
        syncSeedMember(2L, "新闻头条", "MEDIA", newsApiKey, newsSecret);
        syncSeedMember(3L, "微光信息流", "MEDIA", feedApiKey, feedSecret);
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
        // 电商后台专用服务账号（环境变量配置；不存在时创建，已存在但密码轮换时同步更新）
        if (serviceUsername != null && !serviceUsername.isBlank()
            && servicePassword != null && !servicePassword.isBlank()) {
            PlatformUser serviceUser = userRepository.findByUsername(serviceUsername).orElse(null);
            if (serviceUser == null) {
                userRepository.save(new PlatformUser(serviceUsername, passwordService.hash(servicePassword),
                    "ADVERTISER", 1L));
            } else if (!passwordService.check(servicePassword, serviceUser.getPassword()).matches()) {
                serviceUser.setPassword(passwordService.hash(servicePassword));
                userRepository.save(serviceUser);
            }
        }
        // 第四阶段 4A：平台登记媒体广告位（归属只来自 MEDIA 会员，不写死请求体）
        if (platformSlotRepository.findBySlotKey("news-banner-1").isEmpty()) {
            PlatformSlot seeded = new PlatformSlot("news-banner-1", 2L, "首页顶部横幅",
                SlotPlacementCatalog.specFor("home-top"), true);
            seeded.setPlacement("home-top");
            platformSlotRepository.save(seeded);
        }
        if (platformSlotRepository.findBySlotKey("feed-card-1").isEmpty()) {
            PlatformSlot seeded = new PlatformSlot("feed-card-1", 3L, "信息流原生卡片",
                SlotPlacementCatalog.specFor("feed-inline"), true);
            seeded.setPlacement("feed-inline");
            platformSlotRepository.save(seeded);
        }
        if (platformSlotRepository.findBySlotKey("feed-spot-1").isEmpty()) {
            PlatformSlot seeded = new PlatformSlot("feed-spot-1", 3L, "发现页故事栏小广告",
                SlotPlacementCatalog.specFor("feed-spot"), true);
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
        // 展示位置决定规格：修正历史数据里任意填写的尺寸
        for (PlatformSlot slot : platformSlotRepository.findAll()) {
            String canonicalSize = SlotPlacementCatalog.specFor(slot.getPlacement());
            if (canonicalSize != null && !canonicalSize.equals(slot.getSize())) {
                slot.setSize(canonicalSize);
                platformSlotRepository.save(slot);
            }
        }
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
        ensureRichSeedAds();
    }

    private void syncSeedMember(Long id, String name, String type, String apiKey, String secret) {
        Member member = memberRepository.findById(id).orElse(null);
        if (member == null) return;
        boolean dirty = false;
        if (apiKey != null && !apiKey.isBlank() && !apiKey.equals(member.getApiKey())) {
            member.setApiKey(apiKey);
            dirty = true;
        }
        if (secret != null && !secret.isBlank() && !secret.equals(member.getSecret())) {
            member.setSecret(secret);
            dirty = true;
        }
        if (member.getName() == null || member.getName().isBlank()) {
            member.setName(name);
            dirty = true;
        }
        if (member.getType() == null || member.getType().isBlank()) {
            member.setType(type);
            dirty = true;
        }
        if (dirty) memberRepository.save(member);
    }

    /** 七大类各 10 条可投广告：已有 7 条种子之外再补缺 63 条；同类别同出价以便同分轮播。 */
    private void ensureRichSeedAds() {
        List<RichAdSeed> richAds = List.of(
            phone("轻薄手机 随行通讯", "/products/1-phone.webp"),
            phone("高像素手机 记录精彩", "/products/real/gadget-06.jpg"),
            phone("长续航手机 日常使用", "/products/real/news-tech-01.jpg"),
            phone("大屏手机 沉浸视野", "/products/real/news-tech-02.jpg"),
            phone("性能手机 流畅体验", "/products/real/news-tech-03.jpg"),
            phone("拍照手机 轻松出片", "/products/real/news-tech-04.jpg"),
            phone("智能手机 高效互联", "/products/real/news-tech-08.jpg"),
            phone("时尚手机 轻巧上手", "/products/real/feed-food-04.jpg"),
            phone("新品手机 品质之选", "/products/real/news-health-06.jpg"),

            computer("轻薄电脑 移动办公", "/products/2-laptop.png"),
            computer("高性能电脑 流畅创作", "/products/real/gadget-07.jpg"),
            computer("商务电脑 高效协作", "/products/real/news-tech-05.jpg"),
            computer("学习电脑 轻松上手", "/products/real/news-tech-06.jpg"),
            computer("便携笔记本 随身生产力", "/products/real/news-tech-07.jpg"),
            computer("大屏电脑 舒适视野", "/products/real/news-business-01.jpg"),
            computer("办公笔记本 稳定可靠", "/products/real/news-business-04.jpg"),
            computer("创作电脑 灵感加速", "/products/real/news-business-05.jpg"),
            computer("实用电脑 日常优选", "/products/real/news-business-07.jpg"),

            earphone("头戴耳机 沉浸聆听", "/products/real/gadget-03.jpg"),
            earphone("音乐耳机 清晰人声", "/products/real/feed-tech-01.jpg"),
            earphone("通勤耳机 舒适佩戴", "/products/real/feed-tech-02.jpg"),
            earphone("有线耳机 稳定传输", "/products/real/feed-tech-03.jpg"),
            earphone("无线头戴耳机 自由听感", "/products/real/feed-tech-04.jpg"),
            earphone("运动耳机 轻盈随行", "/products/real/feed-tech-05.jpg"),
            earphone("高保真耳机 细节之声", "/products/real/feed-tech-06.jpg"),
            earphone("游戏耳机 环绕体验", "/products/real/feed-tech-07.jpg"),
            earphone("时尚耳机 个性之声", "/products/real/feed-tech-08.jpg"),

            coffee("醇香咖啡豆 每日唤醒", "/products/5-coffee.webp"),
            coffee("精品咖啡豆 丰富层次", "/products/real/food-01.jpg"),
            coffee("新鲜咖啡豆 香气四溢", "/products/real/food-02.jpg"),
            coffee("手冲咖啡 轻松一刻", "/products/real/food-04.jpg"),
            coffee("拿铁咖啡 丝滑日常", "/products/real/food-05.jpg"),
            coffee("咖啡豆优选 居家冲煮", "/products/real/food-06.jpg"),
            coffee("咖啡时光 美味相伴", "/products/real/food-07.jpg"),
            coffee("下午茶咖啡 悠然一刻", "/products/real/food-08.jpg"),
            coffee("咖啡搭档 悦享时光", "/products/real/news-life-02.jpg"),

            outdoor("轻量户外装备 轻松出发", "/products/6-backpack.jpg"),
            outdoor("徒步装备 山野同行", "/products/real/outdoor-01.jpg"),
            outdoor("旅行背包 收纳有序", "/products/real/outdoor-02.jpg"),
            outdoor("露营装备 自在相聚", "/products/real/outdoor-04.jpg"),
            outdoor("登山装备 稳步向上", "/products/real/outdoor-05.jpg"),
            outdoor("户外用品 耐用可靠", "/products/real/outdoor-06.jpg"),
            outdoor("运动装备 活力启程", "/products/real/outdoor-07.jpg"),
            outdoor("远足装备 探索自然", "/products/real/outdoor-08.jpg"),
            outdoor("城市户外 一包通行", "/products/real/feed-life-03.jpg"),

            book("文学好书 阅见世界", "/products/8-books.jpg"),
            book("经典读物 品味书香", "/products/real/books-02.jpg"),
            book("人文图书 开阔视野", "/products/real/books-03.jpg"),
            book("枕边好书 安静阅读", "/products/real/books-04.jpg"),
            book("小说精选 故事相伴", "/products/real/books-05.jpg"),
            book("阅读书单 每日成长", "/products/real/books-06.jpg"),
            book("名家作品 思想共鸣", "/products/real/books-07.jpg"),
            book("书香好礼 阅享生活", "/products/real/books-08.jpg"),
            book("藏书优选 历久弥新", "/products/real/news-culture-08.jpg"),

            watch("智能手表 健康随行", "/products/7-watch.jpg"),
            watch("运动手表 活力记录", "/products/real/news-health-01.jpg"),
            watch("健康手表 日常关怀", "/products/real/news-health-02.jpg"),
            watch("智能腕表 轻松管理", "/products/real/news-health-03.jpg"),
            watch("运动腕表 科学锻炼", "/products/real/news-health-04.jpg"),
            watch("健康腕表 安心陪伴", "/products/real/news-health-05.jpg"),
            watch("时尚手表 简约百搭", "/products/real/news-health-07.jpg"),
            watch("多功能手表 便捷生活", "/products/real/news-health-08.jpg"),
            watch("腕表优选 品质日常", "/products/real/news-sports-01.jpg")
        );
        for (int i = 0; i < richAds.size(); i++) {
            RichAdSeed seed = richAds.get(i);
            double budget = 500.0 + (i % 6) * 100.0;
            ensureSeedAd(seed.title(), seed.tags(), seed.billingType(), budget, seed.bidPrice(), seed.creativeUrl());
        }
    }

    private record RichAdSeed(String title, String tags, String billingType, double bidPrice, String creativeUrl) {}

    private static RichAdSeed phone(String title, String url) {
        return new RichAdSeed(title, "手机,数码,拍照", "CPC", 2.0, url);
    }

    private static RichAdSeed computer(String title, String url) {
        return new RichAdSeed(title, "电脑,数码,办公", "CPM", 20.0, url);
    }

    private static RichAdSeed earphone(String title, String url) {
        return new RichAdSeed(title, "耳机,数码,音乐", "CPC", 1.5, url);
    }

    private static RichAdSeed coffee(String title, String url) {
        return new RichAdSeed(title, "咖啡,食品,饮品", "CPM", 15.0, url);
    }

    private static RichAdSeed outdoor(String title, String url) {
        return new RichAdSeed(title, "户外,运动,旅行", "CPC", 1.0, url);
    }

    private static RichAdSeed book(String title, String url) {
        return new RichAdSeed(title, "文学,图书,阅读", "CPM", 10.0, url);
    }

    private static RichAdSeed watch(String title, String url) {
        return new RichAdSeed(title, "手表,健康,运动", "CPC", 1.8, url);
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
