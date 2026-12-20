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
    private static final String[][] TOPICS = {
        {"手机", "数码", "科技"}, {"电脑", "数码", "办公"},
        {"咖啡", "食品", "生活"}, {"户外", "运动", "旅行"}
    };
    private static final String[] TITLE_PATTERNS = {
        "{主题}日常分享 No.{n}", "今天想聊聊{主题}", "入手{主题}好物，真实体验",
        "关于{主题}的一点小心得", "周末{主题}打卡", "{主题}清单，收藏这一篇够了"
    };
    private static final String[] AUTHORS = {"数码达人", "旅行日记", "咖啡控", "职场菌", "生活方式", "小满", "阿哲", "林间"};

    @PostConstruct
    public void init() {
        LocalDateTime now = LocalDateTime.now();
        if (contentRepository.count() == 0) {
            contentRepository.saveAll(baseContents(now));
        } else {
            backfill();
        }
        ensureDemoVolume(now);
        if (slotRepository.count() == 0) {
            slotRepository.save(new AdSlot("信息流原生卡片", "feed-native", "feed-card-1"));
        }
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

    /** 演示数据量：只在不足 500 条时追加动态，不覆盖已有内容 */
    private void ensureDemoVolume(LocalDateTime now) {
        long missing = TARGET_DEMO_POSTS - contentRepository.count();
        if (missing <= 0) return;
        List<Content> extras = new ArrayList<>((int) missing);
        for (int i = 0; i < missing; i++) {
            String[] topic = TOPICS[i % TOPICS.length];
            String subject = topic[0];
            String tags = String.join(",", topic);
            String title = TITLE_PATTERNS[(i / TOPICS.length) % TITLE_PATTERNS.length]
                .replace("{主题}", subject).replace("{n}", String.valueOf(i + 1));
            String author = AUTHORS[i % AUTHORS.length];
            extras.add(new Content(title,
                "分享最近关于" + subject + "的小发现，欢迎交流。",
                tags, author, author.substring(0, 1), coverFor(tags),
                50 + (i * 29) % 3000, 3 + (i * 7) % 200, now.minusMinutes(35 + i * 23)));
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
            if (c.getPublishedAt() == null) { c.setPublishedAt(now.minusDays(1)); changed = true; }
            if (changed) contentRepository.save(c);
        }
    }
}
