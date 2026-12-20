package com.example.adplatform.config;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ApiSignerTest {
    private static final String SECRET = "test-secret";
    private static final String PATH = "/api/ads/serve";
    private static final String QUERY = "uid=U001&slotId=news-banner-1";

    @Test
    void signAndVerifyPassesForNormalizedQuery() {
        long ts = System.currentTimeMillis();
        String sig = ApiSigner.sign(SECRET, "GET", PATH, QUERY, ts, null);
        // 参数顺序不同、百分号大小写不同、body null 与空串都应验签通过（规范化）
        assertThat(ApiSigner.verify(SECRET, "GET", PATH, "slotId=news-banner-1&uid=U001",
            String.valueOf(ts), "", sig)).isTrue();
        assertThat(ApiSigner.verify(SECRET, "get", PATH, QUERY, String.valueOf(ts), null, sig)).isTrue();

        String encoded1 = ApiSigner.canonicalQuery("q=%e5%92%96%e5%95%a1&tag=数码");
        String encoded2 = ApiSigner.canonicalQuery("tag=数码&q=%E5%92%96%E5%95%A1");
        assertThat(encoded1).isEqualTo(encoded2);
        assertThat(ApiSigner.canonicalQuery(null)).isEmpty();
        assertThat(ApiSigner.canonicalQuery("  ")).isEmpty();
    }

    @Test
    void tamperedQueryBodyOrSecretFails() {
        long ts = System.currentTimeMillis();
        String sig = ApiSigner.sign(SECRET, "GET", PATH, QUERY, ts, "");
        assertThat(ApiSigner.verify(SECRET, "GET", PATH, "uid=U001&slotId=feed-card-1",
            String.valueOf(ts), "", sig)).isFalse();
        assertThat(ApiSigner.verify("other-secret", "GET", PATH, QUERY, String.valueOf(ts), "", sig)).isFalse();

        String body = "{\"uid\":\"U001\"}";
        String bodySig = ApiSigner.sign(SECRET, "POST", "/api/events/browse", "", ts, body);
        assertThat(ApiSigner.verify(SECRET, "POST", "/api/events/browse", "", String.valueOf(ts),
            "{\"uid\":\"U002\"}", bodySig)).isFalse();
        assertThat(ApiSigner.verify(SECRET, "POST", "/api/events/browse", "", String.valueOf(ts),
            body, bodySig)).isTrue();
    }

    @Test
    void timestampWindowIsFiveMinutes() {
        long now = System.currentTimeMillis();
        long within = now - 4 * 60 * 1000L;
        String sigWithin = ApiSigner.sign(SECRET, "GET", PATH, QUERY, within, "");
        assertThat(ApiSigner.verify(SECRET, "GET", PATH, QUERY, String.valueOf(within), "", sigWithin)).isTrue();

        long expired = now - 6 * 60 * 1000L;
        String sigExpired = ApiSigner.sign(SECRET, "GET", PATH, QUERY, expired, "");
        assertThat(ApiSigner.verify(SECRET, "GET", PATH, QUERY, String.valueOf(expired), "", sigExpired)).isFalse();

        long future = now + 6 * 60 * 1000L;
        String sigFuture = ApiSigner.sign(SECRET, "GET", PATH, QUERY, future, "");
        assertThat(ApiSigner.verify(SECRET, "GET", PATH, QUERY, String.valueOf(future), "", sigFuture)).isFalse();

        assertThat(ApiSigner.verify(SECRET, "GET", PATH, QUERY, "not-a-number", "", sigWithin)).isFalse();
        assertThat(ApiSigner.verify(SECRET, "GET", PATH, QUERY, null, "", sigWithin)).isFalse();
        assertThat(ApiSigner.verify(SECRET, "GET", PATH, QUERY, String.valueOf(within), "", null)).isFalse();
        assertThat(ApiSigner.verify("", "GET", PATH, QUERY, String.valueOf(within), "", sigWithin)).isFalse();
    }
}
