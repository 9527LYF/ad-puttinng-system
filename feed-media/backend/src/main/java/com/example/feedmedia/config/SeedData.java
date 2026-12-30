package com.example.feedmedia.config;

import com.example.feedmedia.entity.AdSlot;
import com.example.feedmedia.entity.Content;
import com.example.feedmedia.repository.AdSlotRepository;
import com.example.feedmedia.repository.ContentRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Component
public class SeedData {
    private final ContentRepository contentRepository;
    private final AdSlotRepository slotRepository;

    public SeedData(ContentRepository contentRepository, AdSlotRepository slotRepository) {
        this.contentRepository = contentRepository;
        this.slotRepository = slotRepository;
    }

    private static final int TARGET_DEMO_POSTS = 500;
    // 主题, 标签, 图片目录, 真实感标题
    private static final String[][] TOPICS = {
        {"数码", "数码,科技", "tech", "新入手的降噪耳机，通勤体验直接拉满"},
        {"旅行", "旅行,户外", "travel", "周末去了趟近郊，这家小店真的值得"},
        {"咖啡", "咖啡,美食", "food", "在家复刻了一杯拿铁，记录一下"},
        {"办公", "办公,效率", "life", "桌面改造完成，工作效率提升明显"},
        {"生活", "生活,家居", "life", "把出租屋收拾了一遍，住着舒服多了"},
        {"运动", "运动,健康", "travel", "晨跑一个月，身体状态明显不一样"}
    };
    private static final String[] TITLE_SUFFIXES = {
        "", "｜真实体验", "｜踩坑记录", "｜一周后回访", "｜给想入手的朋友"
    };
    private static final String[] AUTHORS = {"数码阿哲", "小满同学", "咖啡不加糖", "旅行日记本", "职场菌", "林间有风", "一颗柠檬", "周末计划", "木子", "南巷"};

    @PostConstruct
    public void init() {
        LocalDateTime now = LocalDateTime.now();
        if (contentRepository.count() == 0) {
            contentRepository.saveAll(baseContents(now));
        } else {
            backfill();
        }
        upgradeLegacyGenerated(now);
        ensureDemoVolume(now);
        if (slotRepository.count() == 0) {
            AdSlot seeded = new AdSlot("信息流原生卡片", PlacementCatalog.specFor("feed-inline"), "feed-card-1");
            seeded.setPlacement("feed-inline");
            slotRepository.save(seeded);
        }
        // 2026-12-22 验收反馈：发现页故事栏右侧的空白处增加一个真实的小广告版位
        if (slotRepository.findAll().stream().noneMatch(s -> "feed-spot-1".equals(s.getPlatformSlotId()))) {
            AdSlot spot = new AdSlot("发现页故事栏小广告", PlacementCatalog.specFor("feed-spot"), "feed-spot-1");
            spot.setPlacement("feed-spot");
            spot.setEnabled(true);
            spot.setUpdatedAt(now);
            slotRepository.save(spot);
        }
        // 第四阶段：旧广告位补启停状态与更新时间（只填空值）
        List<AdSlot> slotFixes = new ArrayList<>();
        for (AdSlot s : slotRepository.findAll()) {
            boolean changed = false;
            if (s.getEnabled() == null) { s.setEnabled(true); changed = true; }
            if (s.getUpdatedAt() == null) { s.setUpdatedAt(now); changed = true; }
            if ("feed-card-1".equals(s.getPlatformSlotId()) && s.getPlacement() == null) {
                s.setPlacement("feed-inline"); changed = true;
            }
            String canonicalSize = PlacementCatalog.specFor(s.getPlacement());
            if (canonicalSize != null && !canonicalSize.equals(s.getSize())) {
                s.setSize(canonicalSize); changed = true;
            }
            if (changed) slotFixes.add(s);
        }
        if (!slotFixes.isEmpty()) slotRepository.saveAll(slotFixes);
    }

    private static List<Content> baseContents(LocalDateTime now) {
        return List.of(
            new Content("新机上手一周，影像真的顶", "这周换了新旗舰，拍照效果超出预期，随手一拍都是大片。", "手机,数码,科技",
                "数码达人", "D", "covers/feed-tech.svg", 1240, 86, now.minusMinutes(35)),
            new Content("周末徒步打卡，风景绝美", "城市周边的登山路线分享，强烈推荐给想放松的朋友！", "户外,运动,旅行",
                "旅行日记", "T", "covers/feed-outdoor.svg", 892, 54, now.minusHours(2)),
            new Content("在家也能喝出店里的味道", "入手新的手冲装备，周末慢慢磨一壶豆子，太治愈了。", "咖啡,食品,生活",
                "咖啡控", "C", "covers/feed-coffee.svg", 631, 39, now.minusHours(4)),
            new Content("我的办公桌好物分享", "轻薄本 + 降噪耳机，效率直接拉满。", "电脑,数码,办公",
                "职场菌", "W", "covers/feed-desk.svg", 458, 27, now.minusHours(7))
        );
    }

    private static void applyRealPost(Content c, int i, LocalDateTime now) {
        String[] topic = TOPICS[i % TOPICS.length];
        String author = AUTHORS[i % AUTHORS.length];
        c.setTitle(topic[3] + TITLE_SUFFIXES[i % TITLE_SUFFIXES.length]);
        c.setSummary("最近在" + topic[0] + "上花了些时间，记录一点真实感受，也欢迎交流。");
        c.setTags(topic[1]);
        c.setAuthor(author);
        c.setAvatar(author.substring(0, 1));
        // 同一主题内循环使用 8 张不同实拍图，避免所有同类动态复用同一张封面
        c.setCoverUrl("covers/real/" + topic[2] + "-" + String.format("%02d", i / TOPICS.length % 8 + 1) + ".jpg");
        c.setLikes(50 + (i * 29) % 3000);
        c.setComments(0);
        c.setShares(8 + (i * 13) % 260);
        c.setPublishedAt(now.minusMinutes(35 + i * 23));
    }

    /** 把上一轮机械模板动态改写为真实感内容，只处理带旧标记的Generated行 */
    private void upgradeLegacyGenerated(LocalDateTime now) {
        int idx = 0;
        for (Content c : contentRepository.findAll()) {
            String t = c.getTitle();
            boolean legacy = t != null && (t.contains("日常分享 No.") || t.contains("今天想聊聊")
                || (t.contains("入手") && t.contains("好物，真实体验"))
                || t.contains("的一点小心得") || (t.contains("周末") && t.contains("打卡"))
                || t.contains("清单，收藏这一篇够了"));
            if (legacy) {
                applyRealPost(c, idx++, now);
                contentRepository.save(c);
            }
        }
    }

    /** 演示数据量：只在不足 500 条时追加真实感动态，不覆盖已有内容 */
    private void ensureDemoVolume(LocalDateTime now) {
        long missing = TARGET_DEMO_POSTS - contentRepository.count();
        if (missing <= 0) return;
        List<Content> extras = new ArrayList<>((int) missing);
        for (int i = 0; i < missing; i++) {
            Content c = new Content();
            applyRealPost(c, i, now);
            extras.add(c);
        }
        contentRepository.saveAll(extras);
    }

    /** 按标签推断封面，让老库动态也获得配图 */
    private static String coverFor(String tags) {
        if (tags == null) return "covers/feed-tech.svg";
        if (tags.contains("手机") || tags.contains("数码") || tags.contains("电脑") || tags.contains("办公")) return "covers/feed-tech.svg";
        if (tags.contains("户外") || tags.contains("运动") || tags.contains("旅行")) return "covers/feed-outdoor.svg";
        if (tags.contains("咖啡") || tags.contains("生活") || tags.contains("食品")) return "covers/feed-coffee.svg";
        return "covers/feed-desk.svg";
    }

    /** 老库已存在时补齐结构化字段，仅填空值，不覆盖已有数据 */
    private void backfill() {
        LocalDateTime now = LocalDateTime.now();
        for (Content c : contentRepository.findAll()) {
            boolean changed = false;
            if (c.getAuthor() == null || c.getAuthor().isBlank()) { c.setAuthor("微光用户"); changed = true; }
            if (c.getAvatar() == null || c.getAvatar().isBlank()) { c.setAvatar("U"); changed = true; }
            if (c.getCoverUrl() == null || c.getCoverUrl().isBlank()) { c.setCoverUrl(coverFor(c.getTags())); changed = true; }
            if (c.getLikes() == null) { c.setLikes(0); changed = true; }
            if (c.getComments() == null) { c.setComments(0); changed = true; }
            // 转发数：老库首次补列时给演示基线，之后真实转发会在此基础上累加并持久化
            if (c.getShares() == null) { c.setShares(10 + (int) ((c.getId() * 17 + 3) % 260)); changed = true; }
            if (c.getPublishedAt() == null) { c.setPublishedAt(now.minusDays(1)); changed = true; }
            if (changed) contentRepository.save(c);
        }
    }
}
