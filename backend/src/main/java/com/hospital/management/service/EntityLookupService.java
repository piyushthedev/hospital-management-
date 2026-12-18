package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import com.hospital.management.security.ScryptUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

@Component
public class EntityLookupService {

    static final String SQL_FIND_USER_BY_EMAIL = "SELECT id FROM users WHERE LOWER(email) = LOWER(?)";

    private static final String SQL_FIND_DEPT_NAME = "SELECT name FROM departments WHERE id = ?";

    private final JdbcTemplate jdbc;

    public EntityLookupService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public String resolveDepartmentName(String deptId, boolean required) {
        if (HelperUtil.isBlank(deptId)) {
            return null;
        }
        List<Map<String, Object>> depts = jdbc.queryForList(SQL_FIND_DEPT_NAME, deptId);
        if (depts.isEmpty()) {
            if (required) {
                throw new ApiException(404, "Department '" + deptId + "' not found");
            }
            return null;
        }
        return String.valueOf(depts.get(0).get("name"));
    }

    public String resolveOrCreateUser(
            String email,
            String name,
            String phone,
            String role,
            boolean shouldCreate,
            String initialPassword,
            String now
    ) {
        if (HelperUtil.isBlank(email)) {
            return null;
        }
        List<Map<String, Object>> existing = jdbc.queryForList(SQL_FIND_USER_BY_EMAIL, email);
        if (!existing.isEmpty()) {
            return String.valueOf(existing.get(0).get("id"));
        }
        if (!shouldCreate) {
            return null;
        }
        String userId = HelperUtil.generateId("USR");
        jdbc.update("""
                INSERT INTO users (id, email, password_hash, name, role, phone, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?)
                """, userId, email, ScryptUtil.hashPassword(initialPassword), name, role, phone, now, now);
        return userId;
    }

    public String[] resolveDoctor(AuthUser user, String doctorId, String defaultName) {
        String resolvedId = doctorId;
        String resolvedName = defaultName;
        if (user != null && "doctor".equals(user.role())) {
            List<Map<String, Object>> docs = jdbc.queryForList("SELECT id, name FROM doctors WHERE user_id = ?", user.id());
            if (!docs.isEmpty()) {
                return new String[]{String.valueOf(docs.get(0).get("id")), String.valueOf(docs.get(0).get("name"))};
            }
        }
        if (!HelperUtil.isBlank(resolvedId)) {
            List<Map<String, Object>> docs = jdbc.queryForList("SELECT name FROM doctors WHERE id = ?", resolvedId);
            if (!docs.isEmpty()) {
                resolvedName = String.valueOf(docs.get(0).get("name"));
            }
        }
        return new String[]{resolvedId, resolvedName};
    }
}
