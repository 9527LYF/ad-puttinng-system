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
import java.util.Set;

/**
 * 服务端跨站调用的 HMAC 强制校验（第三轮阶段二）。
 * 只保护媒体/电商后端调用的四个接口；identity/*、登录、管理后台及浏览器直连接口不要求签名。
 * secret 一律从 MemberRepository.findByApiKey 读取，未知 Key 直接 401，不再回退 selfSecret。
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

    private final MemberRepository memberRepository;

    public SignatureFilter(MemberRepository memberRepository) {
        this.memberRepository = memberRepository;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) return true;
        return !PROTECTED_PATHS.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        CachedBodyHttpServletRequest cached = new CachedBodyHttpServletRequest(request);
        String key = cached.getHeader("X-Api-Key");
        String ts = cached.getHeader("X-Timestamp");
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
        if (!ApiSigner.verify(member.getSecret(), cached.getMethod(), cached.getRequestURI(),
                cached.getQueryString(), ts, cached.bodyAsString(), sig)) {
            unauthorized(response, "invalid signature");
            return;
        }
        chain.doFilter(cached, response);
    }

    private void unauthorized(HttpServletResponse response, String reason) throws IOException {
        response.setStatus(401);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"error\":\"" + reason + "\"}");
    }
}
