package com.hospital.management.service;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public final class HelperUtil {

    private static final AtomicInteger COUNTER = new AtomicInteger(1000);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneOffset.UTC);
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd").withZone(ZoneOffset.UTC);

    private HelperUtil() {}

    public static String generateId(String prefix) {
        int next = COUNTER.incrementAndGet();
        byte[] bytes = new byte[2];
        RANDOM.nextBytes(bytes);
        String hex = String.format("%02X%02X", bytes[0], bytes[1]);
        return prefix + "-" + next + "-" + hex;
    }

    public static String generateOtp(int length) {
        int safeLen = Math.max(1, Math.min(length, 9));
        int min = 1;
        for (int i = 1; i < safeLen; i++) {
            min *= 10;
        }
        int max = (min * 10) - 1;
        return String.valueOf(min + RANDOM.nextInt(max - min + 1));
    }

    public static String generateBiometricChallenge() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        StringBuilder sb = new StringBuilder(64);
        for (byte b : bytes) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }

    public static String nowUtc() {
        return TS_FMT.format(Instant.now());
    }

    public static String nowUtcPlusSeconds(long seconds) {
        return TS_FMT.format(Instant.now().plusSeconds(seconds));
    }

    public static String todayUtc() {
        return DATE_FMT.format(Instant.now());
    }

    public static String str(Map<String, Object> map, String key, String def) {
        if (map == null || !map.containsKey(key) || map.get(key) == null) return def;
        return String.valueOf(map.get(key));
    }

    public static String strOrNull(Map<String, Object> map, String key) {
        if (map == null || !map.containsKey(key) || map.get(key) == null) return null;
        return String.valueOf(map.get(key));
    }

    public static double toDouble(Object val, double def) {
        if (val == null) return def;
        if (val instanceof Number n) return n.doubleValue();
        try {
            return Double.parseDouble(String.valueOf(val));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static int toInt(Object val, int def) {
        if (val == null) return def;
        if (val instanceof Number n) return n.intValue();
        try {
            return Integer.parseInt(String.valueOf(val));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static long toLong(Object val, long def) {
        if (val == null) return def;
        if (val instanceof Number n) return n.longValue();
        try {
            return Long.parseLong(String.valueOf(val));
        } catch (NumberFormatException e) {
            return def;
        }
    }

    public static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    public static Object valOr(Map<String, Object> data, Map<String, Object> existing, String key) {
        return data.containsKey(key) ? data.get(key) : existing.get(key);
    }

    public static double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    public static void addEq(StringBuilder sql, List<Object> params, String column, String value) {
        if (!isBlank(value)) {
            sql.append(" AND ").append(column).append(" = ?");
            params.add(value);
        }
    }

    public static void addSearch(StringBuilder sql, List<Object> params, String term, String... columns) {
        if (isBlank(term) || columns.length == 0) {
            return;
        }
        sql.append(" AND (");
        String pattern = "%" + term + "%";
        for (int i = 0; i < columns.length; i++) {
            if (i > 0) {
                sql.append(" OR ");
            }
            sql.append("LOWER(COALESCE(").append(columns[i]).append(",'')) LIKE LOWER(?)");
            params.add(pattern);
        }
        sql.append(")");
    }
}
