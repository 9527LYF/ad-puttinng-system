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
    // 主题, 标签, 图片目录, 栏目, 标题池
    private static final String[][] TOPICS = {
        {"科技", "科技,数码,创新", "tech", "科技",
            "端侧 AI 加速落地，终端体验迎来重构"},
        {"财经", "财经,商业,市场", "business", "财经",
            "消费结构悄然变化，商圈客流回暖"},
        {"体育", "体育,赛事,运动", "sports", "体育",
            "全民健身热潮下，城市赛事经济升温"},
        {"文化", "文化,阅读,艺术", "culture", "文化",
            "小众书店逆势生长，阅读空间重新定义"},
        {"生活", "生活,家居,消费", "life", "生活",
            "从一顿早餐开始，都市人的生活节奏慢下来"},
        {"健康", "健康,医疗,养生", "health", "健康",
            "睡眠经济兴起，年轻人开始认真对待休息"}
    };
    private static final String[] TITLE_SUFFIXES = {
        "", "：来自一线的观察", "：变化正在发生", "，一个新的信号", "，我们看到了什么",
        "：数据背后的故事", "，这届用户不一样了", "：从业者怎么说"
    };
    private static final String[] AUTHORS = {"林知远", "周敏", "许清禾", "陈野", "沈青", "顾言", "苏禾", "何岸", "叶宁", "程远"};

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
            AdSlot seeded = new AdSlot("首页顶部横幅", PlacementCatalog.specFor("home-top"), "news-banner-1");
            seeded.setPlacement("home-top");
            slotRepository.save(seeded);
        }
        // 第四阶段：旧广告位补启停状态与更新时间（只填空值）
        List<AdSlot> slotFixes = new ArrayList<>();
        for (AdSlot s : slotRepository.findAll()) {
            boolean changed = false;
            if (s.getEnabled() == null) { s.setEnabled(true); changed = true; }
            if (s.getUpdatedAt() == null) { s.setUpdatedAt(now); changed = true; }
            if ("news-banner-1".equals(s.getPlatformSlotId()) && s.getPlacement() == null) {
                s.setPlacement("home-top"); changed = true;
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

    private static void applyRealArticle(Content c, int i, LocalDateTime now) {
        String[] topic = TOPICS[i % TOPICS.length];
        String subject = topic[0];
        String title = topic[4] + TITLE_SUFFIXES[i % TITLE_SUFFIXES.length];
        String summary = "围绕" + subject + "领域的最新动向，本刊记者走访了多位从业者与用户，梳理值得关注的细节。";
        String body = "记者近日走访了多位" + subject + "领域的从业者和普通用户。受访者普遍提到，过去一年里，需求和供给两端都在发生变化：产品与服务从追求规模转向注重体验，用户也越来越愿意为真正解决痛点的细节买单。\n\n"
            + "在采访中，多位受访者强调了理性判断的重要性——" + subject + "领域的迭代速度很快，但真正经得起时间检验的，依然是对场景的理解与对品质的坚持。本刊将持续关注后续进展。";
        c.setTitle(title);
        c.setSummary(summary);
        c.setTags(topic[1]);
        c.setBody(body);
        // 同一栏目内循环使用 8 张不同实拍图，避免所有同类报道复用同一张封面
        c.setCoverUrl("covers/real/" + topic[2] + "-" + String.format("%02d", i / TOPICS.length % 8 + 1) + ".jpg");
        c.setAuthor(AUTHORS[i % AUTHORS.length]);
        c.setSource("本刊" + topic[3] + "版");
        c.setPublishedAt(now.minusHours(i + 1));
        c.setViews(800 + (i * 137) % 12000);
    }

    /** 把上一轮机械模板文章改写为真实感报道，只处理带旧标记的Generated行 */
    private void upgradeLegacyGenerated(LocalDateTime now) {
        int idx = 0;
        for (Content c : contentRepository.findAll()) {
            String t = c.getTitle();
            boolean legacy = t != null && (t.contains("市场观察：第") || t.contains("的几个新趋势")
                || t.contains("选购指南 2026 版") || t.contains("正在改变生活")
                || t.contains("热点回顾") || t.contains("使用体验分享"));
            if (legacy) {
                applyRealArticle(c, idx++, now);
                contentRepository.save(c);
            }
        }
    }

    /** 演示数据量：只在不足 500 条时追加真实感文章，不覆盖已有内容 */
    private void ensureDemoVolume(LocalDateTime now) {
        long missing = TARGET_DEMO_ARTICLES - contentRepository.count();
        if (missing <= 0) return;
        List<Content> extras = new ArrayList<>((int) missing);
        for (int i = 0; i < missing; i++) {
            Content c = new Content();
            applyRealArticle(c, i, now);
            extras.add(c);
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
