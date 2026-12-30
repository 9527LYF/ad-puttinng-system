package com.example.adplatform.config;

import java.util.Map;

/** 平台登记的广告位规格由媒体展示位置决定，客户端上报的尺寸会被归一化。 */
public final class SlotPlacementCatalog {
    private static final Map<String, String> SPECS = Map.of(
        "home-top", "顶部卡片·封面约190×104",
        "home-right", "右栏卡片·缩略图约76×76",
        "feed-inline", "原生卡片·图片约高180",
        "feed-spot", "小卡片·缩略图约64×64"
    );

    private SlotPlacementCatalog() {}

    public static boolean contains(String placement) {
        return placement != null && SPECS.containsKey(placement);
    }

    public static String specFor(String placement) {
        return placement == null ? null : SPECS.get(placement);
    }
}
