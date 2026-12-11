package com.hospital.management.security;

import jakarta.servlet.http.HttpServletRequest;

import java.util.Map;

public record AuthUser(String id, String email, String name, String role) {
    public static final String REQUEST_ATTR = "HMS_AUTH_USER";

    public static AuthUser fromRequest(HttpServletRequest req) {
        Object attr = req.getAttribute(REQUEST_ATTR);
        if (attr instanceof AuthUser user) {
            return user;
        }
        return null;
    }

    public static AuthUser fromClaims(Map<String, Object> claims) {
        return new AuthUser(
                String.valueOf(claims.get("id")),
                String.valueOf(claims.get("email")),
                String.valueOf(claims.get("name")),
                String.valueOf(claims.get("role"))
        );
    }
}
