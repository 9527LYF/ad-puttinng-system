package com.example.ecommerce.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class SignatureFilter extends OncePerRequestFilter {

    @Value("${site.api.secret}")
    private String selfSecret;

    private final Map<String, String> memberSecrets = new ConcurrentHashMap<>();

    public void registerMember(String apiKey, String secret) {
        memberSecrets.put(apiKey, secret);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !request.getRequestURI().startsWith("/api/internal/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        CachedBodyHttpServletRequest cached = new CachedBodyHttpServletRequest(request);
        String key = cached.getHeader("X-Api-Key");
        String ts = cached.getHeader("X-Timestamp");
        String sig = cached.getHeader("X-Signature");
        String secret = memberSecrets.getOrDefault(key, selfSecret);
        if (!ApiSigner.verify(secret, cached.getMethod(), cached.getRequestURI(), cached.getQueryString(), ts, cached.bodyAsString(), sig)) {
            response.setStatus(401);
            response.getWriter().write("invalid signature");
            return;
        }
        chain.doFilter(cached, response);
    }
}
