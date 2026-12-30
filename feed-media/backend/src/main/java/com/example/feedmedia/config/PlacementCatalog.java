package com.example.feedmedia.config;

import java.util.Map;

/** 信息流广告位的展示位置目录：规格由页面版位决定，前端只读展示，服务端强制派生。 */
public final class PlacementCatalog {
    public static final String DEFAULT_PLACEMENT = "feed-inline";

    private static final Map<String, String> SPECS = Map.of(
        "feed-inline", "原生卡片·图片约高180",
        "feed-spot", "小卡片·缩略图约64×64"
    );

    private PlacementCatalog() {}

    public static boolean contains(String placement) {
        return placement != null && SPECS.containsKey(placement);
    }

    public static String specFor(String placement) {
        return placement == null ? null : SPECS.get(placement);
    }
}
