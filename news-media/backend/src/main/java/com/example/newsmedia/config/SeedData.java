package com.example.newsmedia.config;

import com.example.newsmedia.entity.AdSlot;
import com.example.newsmedia.entity.Content;
import com.example.newsmedia.repository.AdSlotRepository;
import com.example.newsmedia.repository.ContentRepository;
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

    private static final int TARGET_DEMO_ARTICLES = 500;
    private static final String[][] TOPICS = {
        {"手机", "数码", "科技"}, {"电脑", "数码", "办公"},
        {"咖啡", "食品", "生活"}, {"户外", "运动", "旅行"}
    };
    private static final String[] TITLE_PATTERNS = {
        "{主题}市场观察：第 {n} 期", "关于{主题}的几个新趋势", "{主题}选购指南 2026 版",
        "深度解读：{主题}正在改变生活", "一周{主题}热点回顾", "{主题}使用体验分享"
    };
    private static final String[] AUTHORS = {"林知远", "周敏", "许清禾", "陈野", "沈青", "顾言"};
    private static final String[] SOURCES = {"本刊科技版", "本刊数码版", "本刊生活版", "本刊"};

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
            slotRepository.save(new AdSlot("首页顶部横幅", "728x90", "news-banner-1"));
        }
    }

    private static List<Content> baseContents(LocalDateTime now) {
        return List.of(
            new Content("新款旗舰手机发布，影像能力再升级", "最新旗舰手机搭载全新影像系统，拍照体验大幅提升。", "手机,数码,科技",
                "在今日举行的新品发布会上，厂商正式推出新一代旗舰手机。新机在影像系统上进行全面升级，主摄采用更大底传感器，配合全新的图像处理算法，在弱光与复杂光线场景下的成片质量显著提升。\n\n与此同时，新机在续航与散热方面也做了针对性优化，旨在满足重度用户全天使用的需求。业内观察人士认为，影像能力的持续进化仍将是高端手机竞争的核心战场。",
                "covers/tech.svg", "林知远", "本刊科技版", now.minusHours(2), 12840),
            new Content("笔记本电脑选购指南 2026", "从性能到便携，帮你挑到最适合的笔记本。", "电脑,数码,办公",
                "面对市面上琳琅满目的笔记本电脑，如何挑选一台真正适合自己的设备？本刊从处理器性能、屏幕素质、便携性与续航四个维度出发，为不同使用场景给出选购建议。\n\n对于以移动办公为主的用户，轻薄与续航应优先考虑；而有图形处理、视频剪辑需求的用户，则应在显卡与散热规格上投入更多预算。理性选购，避免为用不到的性能买单。",
                "covers/laptop.svg", "周敏", "本刊数码版", now.minusHours(5), 9320),
            new Content("城市咖啡文化悄然兴起", "手冲咖啡成为年轻人的新宠。", "咖啡,食品,生活",
                "近年来，精品咖啡馆在各大城市快速增多，手冲咖啡尤其是年轻消费群体的新宠。与标准化连锁品牌不同，精品咖啡强调产地、烘焙度与冲煮方式的差异，让消费者得以体验更丰富的风味层次。\n\n有店主表示，顾客不再只满足于一杯提神饮品，更愿意了解豆子的来源与背后的故事。这种从'喝咖啡'到'品咖啡'的转变，正在重塑城市的消费图景。",
                "covers/life.svg", "许清禾", "本刊生活版", now.minusHours(8), 6710),
            new Content("户外运动成周末新选择", "登山、徒步成为都市人放松的方式。", "户外,运动,旅行",
                "告别屏幕、走进山野，正成为越来越多都市人度过周末的方式。登山、徒步等轻户外运动不需要复杂装备，却能带来亲近自然的放松感。\n\n专家提醒，参与户外活动应提前了解天气与线路，量力而行，并携带必要的补给与安全装备。文明徒步、无痕山野，才能让这份热爱长久持续。",
                "covers/outdoor.svg", "陈野", "本刊生活版", now.minusHours(12), 5140)
        );
    }

    /** 演示数据量：只在不足 500 条时追加文章，不覆盖已有内容 */
    private void ensureDemoVolume(LocalDateTime now) {
        long missing = TARGET_DEMO_ARTICLES - contentRepository.count();
        if (missing <= 0) return;
        List<Content> extras = new ArrayList<>((int) missing);
        for (int i = 0; i < missing; i++) {
            String[] topic = TOPICS[i % TOPICS.length];
            String subject = topic[0];
            String tags = String.join(",", topic);
            String title = TITLE_PATTERNS[(i / TOPICS.length) % TITLE_PATTERNS.length]
                .replace("{主题}", subject).replace("{n}", String.valueOf(i + 1));
            String body = "本期“" + title + "”围绕" + subject + "展开，从使用场景、选购要点与常见误区三个角度梳理近期值得关注的动态。\n\n"
                + "受访者普遍认为，" + subject + "相关产品与服务的迭代速度正在加快，用户在做选择时更应关注自身实际需求，而非单纯追逐参数。编辑部也整理了若干实用建议，供读者参考。";
            extras.add(new Content(title,
                "本期聚焦" + subject + "，梳理近期值得关注的动态与实用建议。",
                tags, body, coverFor(tags), AUTHORS[i % AUTHORS.length],
                SOURCES[i % SOURCES.length], now.minusHours(i + 1), 800 + (i * 137) % 12000));
        }
        contentRepository.saveAll(extras);
    }

    /** 按标签推断封面，让老库文章也获得与题材匹配的插图 */
    private static String coverFor(String tags) {
        if (tags == null) return "covers/news.svg";
        if (tags.contains("手机") || tags.contains("科技")) return "covers/tech.svg";
        if (tags.contains("电脑") || tags.contains("办公")) return "covers/laptop.svg";
        if (tags.contains("咖啡") || tags.contains("生活") || tags.contains("食品")) return "covers/life.svg";
        if (tags.contains("户外") || tags.contains("运动") || tags.contains("旅行")) return "covers/outdoor.svg";
        return "covers/news.svg";
    }

    /** 老库已存在时补齐新增门户字段，仅填空值，不覆盖已有数据 */
    private void backfill() {
        LocalDateTime now = LocalDateTime.now();
        for (Content c : contentRepository.findAll()) {
            boolean changed = false;
            if (c.getBody() == null || c.getBody().isBlank()) {
                c.setBody(c.getSummary() == null ? "" : c.getSummary() + "\n\n（更多报道内容即将更新。）");
                changed = true;
            }
            if (c.getCoverUrl() == null || c.getCoverUrl().isBlank()
                || "covers/news.svg".equals(c.getCoverUrl())) {
                String cover = coverFor(c.getTags());
                if (!cover.equals(c.getCoverUrl())) { c.setCoverUrl(cover); changed = true; }
            }
            if (c.getAuthor() == null || c.getAuthor().isBlank()) { c.setAuthor("编辑部"); changed = true; }
            if (c.getSource() == null || c.getSource().isBlank()) { c.setSource("本刊"); changed = true; }
            if (c.getPublishedAt() == null) { c.setPublishedAt(now.minusDays(1)); changed = true; }
            if (c.getViews() == null) { c.setViews(0); changed = true; }
            if (changed) contentRepository.save(c);
        }
    }
}
