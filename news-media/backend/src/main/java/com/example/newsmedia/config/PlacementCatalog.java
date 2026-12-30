package com.example.newsmedia.config;

import java.util.Map;

/** 新闻广告位的展示位置目录：规格由页面版位决定，前端只读展示，服务端强制派生。 */
public final class PlacementCatalog {
    public static final String DEFAULT_PLACEMENT = "home-top";

    private static final Map<String, String> SPECS = Map.of(
        "home-top", "顶部卡片·封面约190×104",
        "home-right", "右栏卡片·缩略图约76×76"
    );

    private PlacementCatalog() {}

    public static boolean contains(String placement) {
        return placement != null && SPECS.containsKey(placement);
    }

    public static String specFor(String placement) {
        return placement == null ? null : SPECS.get(placement);
    }
}
