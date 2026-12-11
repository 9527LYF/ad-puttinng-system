package com.example.newsmedia.config;

import com.example.newsmedia.entity.AdSlot;
import com.example.newsmedia.entity.Content;
import com.example.newsmedia.repository.AdSlotRepository;
import com.example.newsmedia.repository.ContentRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class SeedData {
    private final ContentRepository contentRepository;
    private final AdSlotRepository slotRepository;

    public SeedData(ContentRepository contentRepository, AdSlotRepository slotRepository) {
        this.contentRepository = contentRepository;
        this.slotRepository = slotRepository;
    }

    @PostConstruct
    public void init() {
        if (contentRepository.count() == 0) {
            contentRepository.saveAll(List.of(
                new Content("新款旗舰手机发布，影像能力再升级", "最新旗舰手机搭载全新影像系统，拍照体验大幅提升。", "手机,数码,科技"),
                new Content("笔记本电脑选购指南 2026", "从性能到便携，帮你挑到最适合的笔记本。", "电脑,数码,办公"),
                new Content("城市咖啡文化悄然兴起", "手冲咖啡成为年轻人的新宠。", "咖啡,食品,生活"),
                new Content("户外运动成周末新选择", "登山、徒步成为都市人放松的方式。", "户外,运动,旅行")
            ));
        }
        if (slotRepository.count() == 0) {
            slotRepository.save(new AdSlot("首页顶部横幅", "728x90", "news-banner-1"));
        }
    }
}
