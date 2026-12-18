package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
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
    private static final String KEY_DEPT_ID = "department_id";
    private static final String KEY_SHIFT = "shift";
    private static final String KEY_STATUS = "status";
    private static final String KEY_EMAIL = "email";
    private static final String KEY_PHONE = "phone";
    private static final String KEY_SALARY = "salary";
    private static final String SHIFT_MORNING = "morning";
    private static final String MODULE_STAFF = "staff";
    private static final String STAFF_PREFIX = "Staff member ";

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final EntityLookupService lookup;

    public StaffService(JdbcTemplate jdbc, AuditService audit, EntityLookupService lookup) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.lookup = lookup;
    }

    public List<Map<String, Object>> getAll(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM staff WHERE 1=1");
        List<Object> params = new ArrayList<>();

        HelperUtil.addEq(sql, params, "role", filters.get("role"));
        HelperUtil.addEq(sql, params, KEY_DEPT_ID, filters.get(KEY_DEPT_ID));
        HelperUtil.addEq(sql, params, KEY_SHIFT, filters.get(KEY_SHIFT));
        HelperUtil.addEq(sql, params, KEY_STATUS, filters.get(KEY_STATUS));
        HelperUtil.addSearch(sql, params, filters.get("search"), "name", KEY_EMAIL, KEY_PHONE);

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
        String email = HelperUtil.str(data, KEY_EMAIL, "").trim();
        String role = HelperUtil.str(data, "role", "").trim();

        if (HelperUtil.isBlank(name) || HelperUtil.isBlank(email) || HelperUtil.isBlank(role)) {
            throw new ApiException("Name, email, and staff role are required");
        }
        if (!VALID_ROLES.contains(role)) {
            throw new ApiException("Invalid staff role: " + role + ". Must be one of: " + String.join(", ", VALID_ROLES));
        }

        String deptId = HelperUtil.strOrNull(data, KEY_DEPT_ID);
        String deptName = lookup.resolveDepartmentName(deptId, false);
        String phone = HelperUtil.str(data, KEY_PHONE, "");
        String now = HelperUtil.nowUtc();
        String userId = lookup.resolveOrCreateUser(
                email, name, phone, MODULE_STAFF,
                Boolean.TRUE.equals(data.get("create_user_account")),
                HelperUtil.str(data, "initial_password", "Staff123!"),
                now
        );

        String staffId = HelperUtil.generateId("STF");
        jdbc.update("""
                INSERT INTO staff (id, user_id, name, email, phone, role, department_id, department_name, shift, status, joining_date, salary, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'active', ?, ?, ?)
                """,
                staffId, userId, name, email, phone, role, deptId, deptName,
                HelperUtil.str(data, KEY_SHIFT, SHIFT_MORNING),
                HelperUtil.str(data, "joining_date", HelperUtil.todayUtc()),
                HelperUtil.toDouble(data.get(KEY_SALARY), 0.0),
                now
        );

        audit.log(user, "STAFF_REGISTERED", MODULE_STAFF, STAFF_PREFIX + name + " (" + role + ") added");
        return getById(staffId);
    }

    public Map<String, Object> update(String id, Map<String, Object> data, AuthUser user) {
        Map<String, Object> existing = getById(id);

        String deptId = data.containsKey(KEY_DEPT_ID)
                ? HelperUtil.strOrNull(data, KEY_DEPT_ID)
                : HelperUtil.strOrNull(existing, KEY_DEPT_ID);
        String deptName = HelperUtil.strOrNull(existing, "department_name");
        if (data.containsKey(KEY_DEPT_ID) && deptId != null && !deptId.equals(existing.get(KEY_DEPT_ID))) {
            deptName = lookup.resolveDepartmentName(deptId, false);
        }

        String name = String.valueOf(HelperUtil.valOr(data, existing, "name"));
        jdbc.update("""
                UPDATE staff SET
                  name = ?, email = ?, phone = ?, role = ?, department_id = ?, department_name = ?,
                  shift = ?, status = ?, salary = ?
                WHERE id = ?
                """,
                name,
                HelperUtil.valOr(data, existing, KEY_EMAIL),
                HelperUtil.valOr(data, existing, KEY_PHONE),
                HelperUtil.valOr(data, existing, "role"),
                deptId, deptName,
                HelperUtil.valOr(data, existing, KEY_SHIFT),
                HelperUtil.valOr(data, existing, KEY_STATUS),
                HelperUtil.toDouble(HelperUtil.valOr(data, existing, KEY_SALARY), 0.0),
                id
        );

        audit.log(user, "STAFF_UPDATED", MODULE_STAFF, STAFF_PREFIX + name + " (" + id + ") updated");
        return getById(id);
    }

    public Map<String, Object> delete(String id, AuthUser user) {
        Map<String, Object> member = getById(id);
        jdbc.update("DELETE FROM staff WHERE id = ?", id);
        audit.log(user, "STAFF_DELETED", MODULE_STAFF, STAFF_PREFIX + member.get("name") + " (" + id + ") removed");
        return Map.of("success", true, "message", STAFF_PREFIX + member.get("name") + " removed successfully");
    }

    public Map<String, Object> getRoster() {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT id, name, role, department_name, shift, status FROM staff WHERE status = 'active'");
        Map<String, List<Map<String, Object>>> roster = new LinkedHashMap<>();
        roster.put(SHIFT_MORNING, new ArrayList<>());
        roster.put("evening", new ArrayList<>());
        roster.put("night", new ArrayList<>());
        roster.put("rotating", new ArrayList<>());

        for (Map<String, Object> s : list) {
            String shift = HelperUtil.str(s, KEY_SHIFT, SHIFT_MORNING).toLowerCase();
            roster.getOrDefault(shift, roster.get(SHIFT_MORNING)).add(s);
        }
        return new LinkedHashMap<>(roster);
    }
}
