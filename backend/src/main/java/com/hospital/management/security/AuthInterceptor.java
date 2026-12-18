package com.hospital.management.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.Set;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final Set<String> PUBLIC_PATHS = Set.of(
            "/api/health",
            "/api/auth/login",
            "/api/auth/register",
            "/api/auth/otp/send",
            "/api/auth/otp/verify",
            "/api/auth/biometric/challenge",
            "/api/auth/biometric/login"
    );

    private final JwtUtil jwtUtil;

    public AuthInterceptor(JwtUtil jwtUtil) {
        this.jwtUtil = jwtUtil;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String path = request.getRequestURI();
        if (PUBLIC_PATHS.contains(path) || !path.startsWith("/api/")) {
            return true;
        }

        String authHeader = request.getHeader("Authorization");
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return writeError(response, 401, "Authentication required. Missing or malformed Bearer token.");
        }

        String token = authHeader.substring(7).trim();
        Map<String, Object> claims;
        try {
            claims = jwtUtil.verifyToken(token);
        } catch (ApiException ex) {
            return writeError(response, ex.getStatusCode(), ex.getMessage());
        }
        AuthUser authUser = AuthUser.fromClaims(claims);
        request.setAttribute(AuthUser.REQUEST_ATTR, authUser);

        if (handler instanceof HandlerMethod method) {
            RequireRole roleAnn = method.getMethodAnnotation(RequireRole.class);
            if (roleAnn == null) {
                roleAnn = method.getBeanType().getAnnotation(RequireRole.class);
            }
            if (roleAnn != null) {
                boolean allowed = Arrays.asList(roleAnn.value()).contains(authUser.role());
                if (!allowed) {
                    return writeError(response, 403, "Access denied. Required role(s): " + String.join(", ", roleAnn.value()));
                }
            }
        }
        return true;
    }

    private boolean writeError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType("application/json");
        String safe = message == null ? "Unauthorized" : message.replace("\\", "\\\\").replace("\"", "\\\"");
        response.getWriter().write("{\"success\":false,\"error\":\"" + safe + "\",\"details\":null}");
        return false;
    }
}
