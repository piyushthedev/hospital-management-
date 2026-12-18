package com.hospital.management.controller;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ApiResponseUtil {

    static final String KEY_SUCCESS = "success";
    static final String KEY_MESSAGE = "message";
    static final String KEY_COUNT = "count";
    static final String KEY_DATA = "data";
    static final String KEY_PATIENT_ID = "patient_id";
    static final String ROLE_PATIENT = "patient";

    private static final String SQL_FIND_PATIENT_ID =
            "SELECT id FROM patients WHERE user_id = ? OR LOWER(email) = LOWER(?)";

    private ApiResponseUtil() {}

    static Map<String, Object> ok(Object data) {
        return Map.of(KEY_SUCCESS, true, KEY_DATA, data);
    }

    static Map<String, Object> ok(String message, Object data) {
        return Map.of(KEY_SUCCESS, true, KEY_MESSAGE, message, KEY_DATA, data);
    }

    static Map<String, Object> okList(List<?> items) {
        return Map.of(KEY_SUCCESS, true, KEY_COUNT, items.size(), KEY_DATA, items);
    }

    static Map<String, Object> okMerged(String message, Map<String, Object> extra) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put(KEY_SUCCESS, true);
        if (message != null) {
            res.put(KEY_MESSAGE, message);
        }
        res.putAll(extra);
        return res;
    }

    static Map<String, String> scopeFiltersToPatient(JdbcTemplate jdbc, AuthUser user, Map<String, String> params) {
        Map<String, String> filters = new LinkedHashMap<>(params);
        String patientId = resolvePatientId(jdbc, user);
        if (patientId != null) {
            filters.put(KEY_PATIENT_ID, patientId);
        }
        return filters;
    }

    static Map<String, Object> scopeBodyToPatient(JdbcTemplate jdbc, AuthUser user, Map<String, Object> body) {
        Map<String, Object> payload = new LinkedHashMap<>(body);
        String patientId = resolvePatientId(jdbc, user);
        if (patientId != null) {
            payload.put(KEY_PATIENT_ID, patientId);
        }
        return payload;
    }

    static void assertPatientOwnsRecord(JdbcTemplate jdbc, AuthUser user, Object recordPatientId, String errorMsg) {
        if (user == null || !ROLE_PATIENT.equals(user.role())) {
            return;
        }
        String ownedId = resolvePatientId(jdbc, user);
        if (ownedId == null || !ownedId.equals(recordPatientId)) {
            throw new ApiException(403, errorMsg);
        }
    }

    private static String resolvePatientId(JdbcTemplate jdbc, AuthUser user) {
        if (user == null || !ROLE_PATIENT.equals(user.role())) {
            return null;
        }
        List<Map<String, Object>> pats = jdbc.queryForList(SQL_FIND_PATIENT_ID, user.id(), user.email());
        return pats.isEmpty() ? null : String.valueOf(pats.get(0).get("id"));
    }
}
