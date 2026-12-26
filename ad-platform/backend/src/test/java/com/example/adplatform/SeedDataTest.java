package com.example.adplatform;

import com.example.adplatform.config.SeedData;
import com.example.adplatform.entity.Ad;
import com.example.adplatform.entity.Member;
import com.example.adplatform.entity.PlatformSlot;
import com.example.adplatform.entity.PlatformUser;
import com.example.adplatform.repository.AdRepository;
import com.example.adplatform.repository.MemberRepository;
import com.example.adplatform.repository.PlatformSlotRepository;
import com.example.adplatform.repository.PlatformUserRepository;
import com.example.adplatform.service.PasswordService;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SeedDataTest {
    private record Fixture(SeedData seedData, List<Ad> store) {}

    private Fixture fixture(long initialAdCount) {
        MemberRepository memberRepository = mock(MemberRepository.class);
        AdRepository adRepository = mock(AdRepository.class);
        PlatformUserRepository userRepository = mock(PlatformUserRepository.class);
        PlatformSlotRepository slotRepository = mock(PlatformSlotRepository.class);

        when(memberRepository.count()).thenReturn(1L);
        when(userRepository.count()).thenReturn(1L);
        when(userRepository.findByUsername(anyString()))
            .thenReturn(Optional.of(mock(PlatformUser.class)));
        PlatformSlot slot = mock(PlatformSlot.class);
        when(slot.getPlacement()).thenReturn("home-top");
        when(slotRepository.findBySlotKey(anyString())).thenReturn(Optional.of(slot));

        List<Ad> store = new ArrayList<>();
        when(adRepository.count()).thenReturn(initialAdCount);
        when(adRepository.findAll()).thenAnswer(inv -> new ArrayList<>(store));
        when(adRepository.saveAll(anyList())).thenAnswer(inv -> {
            Iterable<Ad> rows = inv.getArgument(0);
            rows.forEach(store::add);
            return store;
        });
        when(adRepository.save(any(Ad.class))).thenAnswer(inv -> {
            Ad ad = inv.getArgument(0);
            if (!store.contains(ad)) store.add(ad);
            return ad;
        });

        return new Fixture(new SeedData(memberRepository, adRepository, userRepository, slotRepository, mock(PasswordService.class)), store);
    }

    private static Ad ad(String title, String targetTags, String creativeUrl) {
        Ad ad = new Ad();
        ad.setMemberId(1L);
        ad.setTitle(title);
        ad.setTargetTags(targetTags);
        ad.setBillingType("CPC");
        ad.setBudget(100.0);
        ad.setBidPrice(1.0);
        ad.setCreativeUrl(creativeUrl);
        ad.setStatus("APPROVED");
        return ad;
    }

    @Test
    void freshSeedAddsSeventyUniqueAdsWithTenPerCategory() {
        Fixture f = fixture(0L);
        f.seedData().init();
        List<Ad> ads = f.store();

        Ad earphone = ads.stream()
            .filter(a -> "无线耳机 音质之选".equals(a.getTitle()))
            .findFirst().orElseThrow();
        assertThat(earphone.getCreativeUrl()).isEqualTo("/products/3-earbuds.jpg");

        Ad watch = ads.stream()
            .filter(a -> "NOVA 智能运动手表 健康监测".equals(a.getTitle()))
            .findFirst().orElseThrow();
        assertThat(watch.getStatus()).isEqualTo("APPROVED");
        assertThat(watch.getBudget()).isGreaterThan(0.0);
        assertThat(watch.getCreativeUrl()).isEqualTo("/products/real/gadget-04.jpg");
        assertThat(watch.getTargetTags().split(",")).contains("手表", "健康", "运动");
        assertThat(ads).hasSize(70);
        assertThat(ads).allSatisfy(a -> {
            assertThat(a.getMemberId()).isEqualTo(1L);
            assertThat(a.getStatus()).isEqualTo("APPROVED");
            assertThat(a.getBudget()).isGreaterThan(0.0);
        });
        assertThat(ads).extracting(Ad::getTitle).doesNotHaveDuplicates();
        assertThat(ads).extracting(Ad::getCreativeUrl).doesNotHaveDuplicates();

        assertCategory(ads, "手机,数码,拍照", "CPC", 2.0);
        assertCategory(ads, "电脑,数码,办公", "CPM", 20.0);
        assertCategory(ads, "耳机,数码,音乐", "CPC", 1.5);
        assertCategory(ads, "咖啡,食品,饮品", "CPM", 15.0);
        assertCategory(ads, "户外,运动,旅行", "CPC", 1.0);
        assertCategory(ads, "文学,图书,阅读", "CPM", 10.0);
        assertCategory(ads, "手表,健康,运动", "CPC", 1.8);

        List<String> allTags = ads.stream().flatMap(a -> List.of(a.getTargetTags().split(",")).stream()).toList();
        for (String tag : List.of("手机", "电脑", "耳机", "咖啡", "户外", "文学", "图书", "阅读",
            "数码", "拍照", "办公", "音乐", "食品", "饮品", "运动", "旅行", "手表", "健康")) {
            assertThat(allTags).as("标签 %s 至少覆盖 10 条", tag).filteredOn(tag::equals).hasSizeGreaterThanOrEqualTo(10);
        }
    }

    @Test
    void existingDatabaseUpgradesOnlyOldEarphoneSeedCreativeAndAddsWatchOnce() {
        Fixture f = fixture(1L);
        Ad oldEarphone = ad("无线耳机 音质之选", "耳机,数码,音乐", "/products/real/gadget-03.jpg");
        Ad uploaded = ad("商家上传广告", "手机,数码", "/uploads/real-upload.png");
        f.store().add(oldEarphone);
        f.store().add(uploaded);

        f.seedData().init();
        assertThat(oldEarphone.getCreativeUrl()).isEqualTo("/products/3-earbuds.jpg");
        assertThat(uploaded.getCreativeUrl()).isEqualTo("/uploads/real-upload.png");
        assertThat(f.store()).filteredOn(a -> "NOVA 智能运动手表 健康监测".equals(a.getTitle())).hasSize(1);

        // 重启重复 init 不重复插入 63 条扩充广告，也不改回已修正素材
        int sizeAfterFirstInit = f.store().size();
        f.seedData().init();
        assertThat(f.store()).hasSize(sizeAfterFirstInit);
        assertThat(f.store()).filteredOn(a -> "NOVA 智能运动手表 健康监测".equals(a.getTitle())).hasSize(1);
        assertThat(oldEarphone.getCreativeUrl()).isEqualTo("/products/3-earbuds.jpg");
    }

    private static void assertCategory(List<Ad> ads, String tags, String billingType, double bidPrice) {
        assertThat(ads).filteredOn(a -> tags.equals(a.getTargetTags()))
            .hasSize(10)
            .allSatisfy(a -> {
                assertThat(a.getBillingType()).isEqualTo(billingType);
                assertThat(a.getBidPrice()).isEqualTo(bidPrice);
            });
    }
}
