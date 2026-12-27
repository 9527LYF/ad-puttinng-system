package com.example.adplatform.config;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;

public final class ApiSigner {
    private ApiSigner() {}

    /** 服务端调用允许的时间偏差：±5 分钟 */
    public static final long MAX_SKEW_MS = 5L * 60 * 1000;

    /**
     * 规范化 query string：解析后按 key/value 重新编码，再按片段字典序排序。
     * 这样参数顺序、百分号大小写、+ 与 %20 的差异不会影响验签结果。
     */
    public static String canonicalQuery(String rawQuery) {
        if (rawQuery == null || rawQuery.isBlank()) return "";
        List<String> parts = new ArrayList<>();
        for (String pair : rawQuery.split("&")) {
            if (pair.isEmpty()) continue;
            int idx = pair.indexOf('=');
            String k = idx >= 0 ? pair.substring(0, idx) : pair;
            String v = idx >= 0 ? pair.substring(idx + 1) : "";
            try {
                k = URLDecoder.decode(k, StandardCharsets.UTF_8);
                v = URLDecoder.decode(v, StandardCharsets.UTF_8);
            } catch (IllegalArgumentException ignored) {
                // 非法转义时保留原始片段
            }
            parts.add(URLEncoder.encode(k, StandardCharsets.UTF_8) + "="
                + URLEncoder.encode(v, StandardCharsets.UTF_8));
        }
        Collections.sort(parts);
        return String.join("&", parts);
    }

    public static String sign(String secret, String method, String path, String rawQuery, long timestamp, String body) {
        return sign(secret, method, path, rawQuery, timestamp, "", body);
    }

    public static String sign(String secret, String method, String path, String rawQuery,
                              long timestamp, String nonce, String body) {
        String payload = method.toUpperCase() + "\n" + path + "\n" + canonicalQuery(rawQuery) + "\n"
            + timestamp + "\n" + (nonce == null ? "" : nonce) + "\n" + (body == null ? "" : body);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("failed to sign request", e);
        }
    }

    public static boolean verify(String secret, String method, String path, String rawQuery,
                                 String timestamp, String body, String signature) {
        return verify(secret, method, path, rawQuery, timestamp, "", body, signature);
    }

    public static boolean verify(String secret, String method, String path, String rawQuery,
                                 String timestamp, String nonce, String body, String signature) {
        if (secret == null || secret.isBlank() || timestamp == null || signature == null) return false;
        try {
            long ts = Long.parseLong(timestamp);
            if (Math.abs(System.currentTimeMillis() - ts) > MAX_SKEW_MS) return false;
            String expected = sign(secret, method, path, rawQuery, ts, nonce, body);
            return constantTimeEquals(expected, signature);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        byte[] x = a.getBytes(StandardCharsets.UTF_8);
        byte[] y = b.getBytes(StandardCharsets.UTF_8);
        if (x.length != y.length) return false;
        int diff = 0;
        for (int i = 0; i < x.length; i++) diff |= x[i] ^ y[i];
        return diff == 0;
    }
}
