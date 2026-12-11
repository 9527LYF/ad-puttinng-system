package com.example.feedmedia.config;

import com.example.feedmedia.entity.AdSlot;
import com.example.feedmedia.entity.Content;
import com.example.feedmedia.repository.AdSlotRepository;
import com.example.feedmedia.repository.ContentRepository;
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
                new Content("@数码达人：新机上手一周，影像真的顶", "这周换了新旗舰，拍照效果超出预期，随手一拍都是大片。", "手机,数码,科技"),
                new Content("@旅行日记 db618：周末徒步打卡", "城市周边的登山路线分享，风景绝美，强烈推荐！", "户外,运动,旅行"),
                new Content("@咖啡控：在家也能喝出店里的味道", "入手新的手冲装备，周末慢慢磨一壶豆子，太治愈了。", "咖啡,食品,生活"),
                new Content("@职场菌：我的办公桌好物分享", "轻薄本 + 降噪耳机，效率直接拉满。", "电脑,数码,办公")
            ));
        }
        if (slotRepository.count() == 0) {
            slotRepository.save(new AdSlot("信息流原生卡片", "feed-native", "feed-card-1"));
        }
    }
}
