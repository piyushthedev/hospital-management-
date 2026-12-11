package com.hospital.management.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class JwtUtil {

    private final byte[] secretBytes;
    private final long expiresInMs;
    private final ObjectMapper objectMapper;

    public JwtUtil(
            @Value("${app.jwt.secret:hospital-mgmt-sys-super-secret-key-2026}") String secret,
            @Value("${app.jwt.expires-in-ms:86400000}") long expiresInMs,
            ObjectMapper objectMapper
    ) {
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.expiresInMs = expiresInMs;
        this.objectMapper = objectMapper;
    }

    public String generateToken(Map<String, Object> claims) {
        Map<String, Object> header = Map.of("alg", "HS256", "typ", "JWT");
        long nowMs = System.currentTimeMillis();
        Map<String, Object> payload = new LinkedHashMap<>(claims);
        payload.put("iat", nowMs / 1000L);
        payload.put("exp", (nowMs + expiresInMs) / 1000L);

        String encodedHeader = base64UrlEncode(objectMapper.writeValueAsString(header).getBytes(StandardCharsets.UTF_8));
        String encodedPayload = base64UrlEncode(objectMapper.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8));
        String signingInput = encodedHeader + "." + encodedPayload;
        String signature = signHmacSha256(signingInput);
        return signingInput + "." + signature;
    }

    public Map<String, Object> verifyToken(String token) {
        if (token == null || token.isBlank()) {
            throw new ApiException(401, "Token missing or invalid");
        }
        String[] parts = token.split("\\.");
        if (parts.length != 3) {
            throw new ApiException(401, "Malformed token");
        }
        String signingInput = parts[0] + "." + parts[1];
        String expectedSig = signHmacSha256(signingInput);
        if (!MessageDigest.isEqual(
                parts[2].getBytes(StandardCharsets.UTF_8),
                expectedSig.getBytes(StandardCharsets.UTF_8))) {
            throw new ApiException(401, "Invalid token signature");
        }

        byte[] decoded = Base64.getUrlDecoder().decode(parts[1]);
        Map<String, Object> payload = objectMapper.readValue(
                new String(decoded, StandardCharsets.UTF_8),
                new TypeReference<>() {}
        );

        Object expObj = payload.get("exp");
        if (expObj instanceof Number expNum) {
            long nowSec = System.currentTimeMillis() / 1000L;
            if (expNum.longValue() < nowSec) {
                throw new ApiException(401, "Token expired");
            }
        }
        return payload;
    }

    private String signHmacSha256(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretBytes, "HmacSHA256"));
            byte[] raw = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return base64UrlEncode(raw);
        } catch (Exception e) {
            throw new IllegalStateException("HMAC failure", e);
        }
    }

    private static String base64UrlEncode(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
