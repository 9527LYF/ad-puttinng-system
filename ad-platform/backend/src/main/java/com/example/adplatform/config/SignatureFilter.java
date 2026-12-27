package com.example.adplatform.config;

import com.example.adplatform.entity.Member;
import com.example.adplatform.repository.MemberRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 服务端跨站调用的 HMAC 强制校验（第三轮阶段二）。
 * 只保护媒体/电商后端调用的接口；identity/*、登录、管理后台及浏览器直连接口不要求签名。
 * secret 一律从 MemberRepository.findByApiKey 读取，未知 Key 直接 401，不再回退 selfSecret。
 * 阶段 7：路径按规范化结果匹配（防矩阵参数/百分号编码绕过），并拒绝时间窗内重复签名。
 */
@Component
public class SignatureFilter extends OncePerRequestFilter {

    private static final Set<String> PROTECTED_PATHS = Set.of(
        "/api/events/browse",
        "/api/events/impression",
        "/api/events/click",
        "/api/ads/serve",
        "/api/media/slots/sync"
    );
    private static final long CLEANUP_INTERVAL_MS = 60_000L;
    private static final int CLEANUP_SIZE_THRESHOLD = 50_000;

    private final MemberRepository memberRepository;
    private final ConcurrentHashMap<String, Long> seenSignatures = new ConcurrentHashMap<>();
    private volatile long lastCleanupAt = 0L;

    public SignatureFilter(MemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) return true;
        String rawUri = request.getRequestURI();
        String normalized = normalizePath(rawUri);
        return !PROTECTED_PATHS.contains(rawUri) && !PROTECTED_PATHS.contains(normalized);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        CachedBodyHttpServletRequest cached = new CachedBodyHttpServletRequest(request);
        String rawUri = cached.getRequestURI();
        if (!PROTECTED_PATHS.contains(rawUri) || !PROTECTED_PATHS.contains(normalizePath(rawUri))) {
            unauthorized(response, "invalid path");
            return;
        }
        String key = cached.getHeader("X-Api-Key");
        String ts = cached.getHeader("X-Timestamp");
        String nonce = cached.getHeader("X-Nonce");
        String sig = cached.getHeader("X-Signature");
        if (key == null || key.isBlank()) {
            unauthorized(response, "missing api key");
            return;
        }
        Member member = memberRepository.findByApiKey(key).orElse(null);
        if (member == null || member.getSecret() == null || member.getSecret().isBlank()) {
            unauthorized(response, "unknown api key");
            return;
        }
        if (!ApiSigner.verify(member.getSecret(), cached.getMethod(), rawUri,
                cached.getQueryString(), ts, nonce, cached.bodyAsString(), sig)) {
            unauthorized(response, "invalid signature");
            return;
        }
        long now = System.currentTimeMillis();
        cleanup(now);
        long expiresAt = Long.parseLong(ts) + ApiSigner.MAX_SKEW_MS;
        if (seenSignatures.putIfAbsent(sig, expiresAt) != null) {
            unauthorized(response, "replayed request");
            return;
        }
        chain.doFilter(cached, response);
    }

    private void cleanup(long now) {
        if (now - lastCleanupAt < CLEANUP_INTERVAL_MS && seenSignatures.size() < CLEANUP_SIZE_THRESHOLD) return;
        lastCleanupAt = now;
        seenSignatures.entrySet().removeIf(entry -> entry.getValue() < now);
    }

    /** 解码百分号编码、剥离矩阵参数、合并重复斜杠并去掉尾部斜杠。 */
    static String normalizePath(String rawUri) {
        if (rawUri == null || rawUri.isEmpty()) return "";
        String decoded;
        try {
            decoded = URLDecoder.decode(rawUri.replace("+", "%2B"), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return "\u0000invalid";
        }
        StringBuilder sb = new StringBuilder();
        for (String segment : decoded.split("/", -1)) {
            int semi = segment.indexOf(';');
            if (semi >= 0) segment = segment.substring(0, semi);
            sb.append(segment).append('/');
        }
        String path = sb.length() > 0 ? sb.substring(0, sb.length() - 1) : "";
        path = path.replaceAll("/{2,}", "/");
        while (path.length() > 1 && path.endsWith("/")) path = path.substring(0, path.length() - 1);
        if (!path.startsWith("/")) path = "/" + path;
        return path;
    }

    private void unauthorized(HttpServletResponse response, String reason) throws IOException {
        response.setStatus(401);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"error\":\"" + reason + "\"}");
    }
}
