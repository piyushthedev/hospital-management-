package com.hospital.management.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lightweight per-client-IP fixed-window rate limiter protecting authentication
 * and OTP endpoints against credential stuffing and OTP brute-force bursts.
 */
@Component
public class AuthRateLimitInterceptor implements HandlerInterceptor {

    private static final long WINDOW_SECONDS = 60L;
    private static final int MAX_BUCKETS = 10_000;

    private static final Set<String> OTP_PATHS = Set.of(
            "/api/auth/otp/send",
            "/api/auth/otp/verify"
    );
    private static final Set<String> AUTH_PATHS = Set.of(
            "/api/auth/login",
            "/api/auth/register"
    );

    private final boolean enabled;
    private final int authPerMinute;
    private final int otpPerMinute;
    private final ConcurrentHashMap<String, WindowBucket> buckets = new ConcurrentHashMap<>();

    public AuthRateLimitInterceptor(
            @Value("${app.ratelimit.enabled:true}") boolean enabled,
            @Value("${app.ratelimit.auth-per-minute:30}") int authPerMinute,
            @Value("${app.ratelimit.otp-per-minute:10}") int otpPerMinute
    ) {
        this.enabled = enabled;
        this.authPerMinute = Math.max(1, authPerMinute);
        this.otpPerMinute = Math.max(1, otpPerMinute);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if (!enabled || "OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String path = request.getRequestURI();
        String scope;
        int limit;
        if (OTP_PATHS.contains(path)) {
            scope = "otp";
            limit = otpPerMinute;
        } else if (AUTH_PATHS.contains(path)) {
            scope = "auth";
            limit = authPerMinute;
        } else {
            return true;
        }

        long nowSec = Instant.now().getEpochSecond();
        String key = scope + ":" + resolveClientIp(request);

        if (buckets.size() >= MAX_BUCKETS && !buckets.containsKey(key)) {
            pruneExpired(nowSec);
            if (buckets.size() >= MAX_BUCKETS) {
                return reject(response, WINDOW_SECONDS);
            }
        }

        AtomicBoolean allowed = new AtomicBoolean(true);
        AtomicLong retryAfter = new AtomicLong(WINDOW_SECONDS);

        buckets.compute(key, (k, existing) -> {
            if (existing == null || nowSec - existing.windowStartSec >= WINDOW_SECONDS) {
                return new WindowBucket(nowSec, 1);
            }
            if (existing.count >= limit) {
                allowed.set(false);
                long remaining = WINDOW_SECONDS - (nowSec - existing.windowStartSec);
                retryAfter.set(Math.max(1L, remaining));
                return existing;
            }
            return new WindowBucket(existing.windowStartSec, existing.count + 1);
        });

        if (!allowed.get()) {
            return reject(response, retryAfter.get());
        }
        return true;
    }

    private void pruneExpired(long nowSec) {
        buckets.entrySet().removeIf(entry -> nowSec - entry.getValue().windowStartSec >= WINDOW_SECONDS);
    }

    private String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        if (isLoopback(remoteAddr)) {
            String realIp = request.getHeader("X-Real-IP");
            if (realIp != null && !realIp.isBlank()) {
                return realIp.trim();
            }
            String forwarded = request.getHeader("X-Forwarded-For");
            if (forwarded != null && !forwarded.isBlank()) {
                int comma = forwarded.indexOf(',');
                return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
            }
        }
        return remoteAddr != null && !remoteAddr.isBlank() ? remoteAddr.trim() : "unknown";
    }

    private boolean isLoopback(String addr) {
        return "127.0.0.1".equals(addr) || "::1".equals(addr) || "0:0:0:0:0:0:0:1".equals(addr);
    }

    private boolean reject(HttpServletResponse response, long retryAfterSec) throws IOException {
        response.setStatus(429);
        response.setHeader("Retry-After", String.valueOf(retryAfterSec));
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json");
        response.getWriter().write(
                "{\"success\":false,\"error\":\"Too many requests. Please wait "
                        + retryAfterSec
                        + " seconds and try again.\",\"details\":null}"
        );
        return false;
    }

    private record WindowBucket(long windowStartSec, int count) {}
}
