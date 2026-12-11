package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import com.hospital.management.security.ScryptUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class StaffService {

    private static final Set<String> VALID_ROLES = Set.of("nurse", "receptionist", "lab_technician", "pharmacist", "accountant", "admin_assistant");

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public StaffService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public List<Map<String, Object>> getAll(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM staff WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (!HelperUtil.isBlank(filters.get("role"))) {
            sql.append(" AND role = ?");
            params.add(filters.get("role"));
        }
        if (!HelperUtil.isBlank(filters.get("department_id"))) {
            sql.append(" AND department_id = ?");
            params.add(filters.get("department_id"));
        }
        if (!HelperUtil.isBlank(filters.get("shift"))) {
            sql.append(" AND shift = ?");
            params.add(filters.get("shift"));
        }
        if (!HelperUtil.isBlank(filters.get("status"))) {
            sql.append(" AND status = ?");
            params.add(filters.get("status"));
        }
        if (!HelperUtil.isBlank(filters.get("search"))) {
            sql.append(" AND (LOWER(name) LIKE LOWER(?) OR LOWER(email) LIKE LOWER(?) OR LOWER(COALESCE(phone,'')) LIKE LOWER(?))");
            String term = "%" + filters.get("search") + "%";
            params.add(term); params.add(term); params.add(term);
        }

        sql.append(" ORDER BY name ASC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM staff WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Staff member with ID '" + id + "' not found");
        return list.get(0);
    }

    public Map<String, Object> create(Map<String, Object> data, AuthUser user) {
        String name = HelperUtil.str(data, "name", "").trim();
        String email = HelperUtil.str(data, "email", "").trim();
        String role = HelperUtil.str(data, "role", "").trim();

        if (HelperUtil.isBlank(name) || HelperUtil.isBlank(email) || HelperUtil.isBlank(role)) {
            throw new ApiException("Name, email, and staff role are required");
        }
        if (!VALID_ROLES.contains(role)) {
            throw new ApiException("Invalid staff role: " + role + ". Must be one of: " + String.join(", ", VALID_ROLES));
        }

        String deptId = HelperUtil.strOrNull(data, "department_id");
        String deptName = null;
        if (!HelperUtil.isBlank(deptId)) {
            List<Map<String, Object>> depts = jdbc.queryForList("SELECT name FROM departments WHERE id = ?", deptId);
            if (!depts.isEmpty()) deptName = String.valueOf(depts.get(0).get("name"));
        }

        String phone = HelperUtil.str(data, "phone", "");
        String now = HelperUtil.nowUtc();
        String userId = null;
        List<Map<String, Object>> existingUsers = jdbc.queryForList("SELECT id FROM users WHERE LOWER(email) = LOWER(?)", email);
        if (!existingUsers.isEmpty()) {
            userId = String.valueOf(existingUsers.get(0).get("id"));
        } else if (Boolean.TRUE.equals(data.get("create_user_account"))) {
            userId = HelperUtil.generateId("USR");
            String initPass = HelperUtil.str(data, "initial_password", "Staff123!");
            jdbc.update("""
                    INSERT INTO users (id, email, password_hash, name, role, phone, is_active, created_at, updated_at)
                    VALUES (?, ?, ?, ?, 'staff', ?, 1, ?, ?)
                    """, userId, email, ScryptUtil.hashPassword(initPass), name, phone, now, now);
        }

        String staffId = HelperUtil.generateId("STF");
        jdbc.update("""
                INSERT INTO staff (id, user_id, name, email, phone, role, department_id, department_name, shift, status, joining_date, salary, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'active', ?, ?, ?)
                """,
                staffId, userId, name, email, phone, role, deptId, deptName,
                HelperUtil.str(data, "shift", "morning"),
                HelperUtil.str(data, "joining_date", HelperUtil.todayUtc()),
                HelperUtil.toDouble(data.get("salary"), 0.0),
                now
        );

        audit.log(user, "STAFF_REGISTERED", "staff", "Staff member " + name + " (" + role + ") added");
        return getById(staffId);
    }

    public Map<String, Object> update(String id, Map<String, Object> data, AuthUser user) {
        Map<String, Object> existing = getById(id);

        String deptId = data.containsKey("department_id") ? HelperUtil.strOrNull(data, "department_id") : HelperUtil.strOrNull(existing, "department_id");
        String deptName = HelperUtil.strOrNull(existing, "department_name");
        if (data.containsKey("department_id") && deptId != null && !deptId.equals(existing.get("department_id"))) {
            List<Map<String, Object>> depts = jdbc.queryForList("SELECT name FROM departments WHERE id = ?", deptId);
            deptName = depts.isEmpty() ? null : String.valueOf(depts.get(0).get("name"));
        }

        String name = data.containsKey("name") ? String.valueOf(data.get("name")) : String.valueOf(existing.get("name"));
        jdbc.update("""
                UPDATE staff SET
                  name = ?, email = ?, phone = ?, role = ?, department_id = ?, department_name = ?,
                  shift = ?, status = ?, salary = ?
                WHERE id = ?
                """,
                name,
                data.containsKey("email") ? data.get("email") : existing.get("email"),
                data.containsKey("phone") ? data.get("phone") : existing.get("phone"),
                data.containsKey("role") ? data.get("role") : existing.get("role"),
                deptId, deptName,
                data.containsKey("shift") ? data.get("shift") : existing.get("shift"),
                data.containsKey("status") ? data.get("status") : existing.get("status"),
                data.containsKey("salary") ? HelperUtil.toDouble(data.get("salary"), 0.0) : HelperUtil.toDouble(existing.get("salary"), 0.0),
                id
        );

        audit.log(user, "STAFF_UPDATED", "staff", "Staff member " + name + " (" + id + ") updated");
        return getById(id);
    }

    public Map<String, Object> delete(String id, AuthUser user) {
        Map<String, Object> member = getById(id);
        jdbc.update("DELETE FROM staff WHERE id = ?", id);
        audit.log(user, "STAFF_DELETED", "staff", "Staff member " + member.get("name") + " (" + id + ") removed");
        return Map.of("success", true, "message", "Staff member " + member.get("name") + " removed successfully");
    }

    public Map<String, Object> getRoster() {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT id, name, role, department_name, shift, status FROM staff WHERE status = 'active'");
        Map<String, List<Map<String, Object>>> roster = new LinkedHashMap<>();
        roster.put("morning", new ArrayList<>());
        roster.put("evening", new ArrayList<>());
        roster.put("night", new ArrayList<>());
        roster.put("rotating", new ArrayList<>());

        for (Map<String, Object> s : list) {
            String shift = HelperUtil.str(s, "shift", "morning").toLowerCase();
            if (roster.containsKey(shift)) {
                roster.get(shift).add(s);
            } else {
                roster.get("morning").add(s);
            }
        }
        return new LinkedHashMap<>(roster);
    }
}
