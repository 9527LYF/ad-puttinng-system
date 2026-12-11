package com.example.adplatform.config;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;

public final class ApiSigner {
    private ApiSigner() {}

    public static String sign(String secret, String method, String path, long timestamp, String body) {
        String payload = method.toUpperCase() + "\n" + path + "\n" + timestamp + "\n" + (body == null ? "" : body);
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("failed to sign request", e);
        }
    }

    public static boolean verify(String secret, String method, String path, String timestamp, String body, String signature) {
        if (timestamp == null || signature == null) return false;
        try {
            long ts = Long.parseLong(timestamp);
            String expected = sign(secret, method, path, ts, body);
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), signature.getBytes(StandardCharsets.UTF_8));
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static class MessageDigest {
        static boolean isEqual(byte[] a, byte[] b) {
            if (a.length != b.length) return false;
            int diff = 0;
            for (int i = 0; i < a.length; i++) diff |= a[i] ^ b[i];
            return diff == 0;
        }
    }
}
