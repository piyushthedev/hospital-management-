package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import com.hospital.management.security.ScryptUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class AdminService {

    private static final String MODULE_ADMIN = "admin";
    private static final String TEMP_PASS_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789";
    private static final SecureRandom TEMP_PASS_RANDOM = new SecureRandom();
    private static final Set<String> ALLOWED_ROLES = Set.of(MODULE_ADMIN, "doctor", "staff", "lab_staff", "pharmacist", "patient", "accountant");
    private static final String KEY_TOTAL = "total";
    private static final String KEY_AVAILABLE = "available";
    private static final String KEY_STATUS = "status";
    private static final String KEY_WARD_TYPE = "ward_type";
    private static final String KEY_DEPT_ID = "department_id";
    private static final String KEY_DAILY_RATE = "daily_rate";
    private static final String SQL_BED_BY_ID = "SELECT * FROM beds WHERE id = ?";

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final EntityLookupService lookup;

    public AdminService(JdbcTemplate jdbc, AuditService audit, EntityLookupService lookup) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.lookup = lookup;
    }

    public Map<String, Object> getOverview() {
        Map<String, Object> patientStats = jdbc.queryForMap("""
                SELECT
                  COUNT(*) as total,
                  SUM(CASE WHEN status = 'admitted' THEN 1 ELSE 0 END) as admitted,
                  SUM(CASE WHEN status = 'outpatient' THEN 1 ELSE 0 END) as outpatient
                FROM patients
                """);

        Map<String, Object> doctorStats = jdbc.queryForMap("""
                SELECT
                  COUNT(*) as total,
                  SUM(CASE WHEN availability_status = 'available' THEN 1 ELSE 0 END) as available,
                  SUM(CASE WHEN availability_status = 'in_consultation' THEN 1 ELSE 0 END) as in_consultation
                FROM doctors
                """);

        Long staffCount = jdbc.queryForObject("SELECT COUNT(*) FROM staff WHERE status = 'active'", Long.class);
        Long departmentCount = jdbc.queryForObject("SELECT COUNT(*) FROM departments WHERE status = 'active'", Long.class);

        Map<String, Object> bedStats = jdbc.queryForMap("""
                SELECT
                  COUNT(*) as total,
                  SUM(CASE WHEN status = 'occupied' THEN 1 ELSE 0 END) as occupied,
                  SUM(CASE WHEN status = 'available' THEN 1 ELSE 0 END) as available,
                  SUM(CASE WHEN status = 'maintenance' THEN 1 ELSE 0 END) as maintenance
                FROM beds
                """);

        long bedTotal = HelperUtil.toLong(bedStats.get(KEY_TOTAL), 0);
        long bedOccupied = HelperUtil.toLong(bedStats.get("occupied"), 0);
        double occupancyRate = bedTotal > 0 ? Math.round(((double) bedOccupied / bedTotal) * 1000.0) / 10.0 : 0.0;

        String today = HelperUtil.todayUtc();
        Map<String, Object> todayApts = jdbc.queryForMap("""
                SELECT
                  COUNT(*) as total,
                  SUM(CASE WHEN status = 'completed' THEN 1 ELSE 0 END) as completed,
                  SUM(CASE WHEN status = 'in_progress' THEN 1 ELSE 0 END) as in_progress,
                  SUM(CASE WHEN status = 'confirmed' THEN 1 ELSE 0 END) as confirmed,
                  SUM(CASE WHEN status = 'scheduled' THEN 1 ELSE 0 END) as scheduled
                FROM appointments
                WHERE appointment_date = ?
                """, today);

        Map<String, Object> finance = jdbc.queryForMap("""
                SELECT
                  COALESCE(SUM(total_amount), 0.0) as total_invoiced,
                  COALESCE(SUM(paid_amount), 0.0) as total_revenue,
                  COALESCE(SUM(total_amount - paid_amount), 0.0) as pending_balance
                FROM invoices
                """);

        List<Map<String, Object>> recentLogs = jdbc.queryForList("SELECT * FROM audit_logs ORDER BY created_at DESC LIMIT 10");

        Map<String, Object> metrics = new LinkedHashMap<>();
        metrics.put("patients", Map.of(
                KEY_TOTAL, HelperUtil.toLong(patientStats.get(KEY_TOTAL), 0),
                "admitted", HelperUtil.toLong(patientStats.get("admitted"), 0),
                "outpatient", HelperUtil.toLong(patientStats.get("outpatient"), 0)
        ));
        metrics.put("doctors", Map.of(
                KEY_TOTAL, HelperUtil.toLong(doctorStats.get(KEY_TOTAL), 0),
                KEY_AVAILABLE, HelperUtil.toLong(doctorStats.get(KEY_AVAILABLE), 0),
                "in_consultation", HelperUtil.toLong(doctorStats.get("in_consultation"), 0)
        ));
        metrics.put("staff_total", staffCount != null ? staffCount : 0L);
        metrics.put("departments_total", departmentCount != null ? departmentCount : 0L);
        metrics.put("beds", Map.of(
                KEY_TOTAL, bedTotal,
                "occupied", bedOccupied,
                KEY_AVAILABLE, HelperUtil.toLong(bedStats.get(KEY_AVAILABLE), 0),
                "maintenance", HelperUtil.toLong(bedStats.get("maintenance"), 0),
                "occupancy_rate", occupancyRate
        ));
        metrics.put("today_appointments", Map.of(
                KEY_TOTAL, HelperUtil.toLong(todayApts.get(KEY_TOTAL), 0),
                "completed", HelperUtil.toLong(todayApts.get("completed"), 0),
                "in_progress", HelperUtil.toLong(todayApts.get("in_progress"), 0),
                "confirmed", HelperUtil.toLong(todayApts.get("confirmed"), 0),
                "scheduled", HelperUtil.toLong(todayApts.get("scheduled"), 0)
        ));
        metrics.put("financials", Map.of(
                "total_revenue", HelperUtil.toDouble(finance.get("total_revenue"), 0.0),
                "pending_balance", HelperUtil.toDouble(finance.get("pending_balance"), 0.0),
                "total_invoiced", HelperUtil.toDouble(finance.get("total_invoiced"), 0.0)
        ));

        return Map.of("metrics", metrics, "recent_activity", recentLogs);
    }

    public List<Map<String, Object>> getAuditLogs(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM audit_logs WHERE 1=1");
        List<Object> params = new ArrayList<>();
        HelperUtil.addEq(sql, params, "module", filters.get("module"));
        HelperUtil.addEq(sql, params, "action", filters.get("action"));
        HelperUtil.addEq(sql, params, "user_id", filters.get("user_id"));
        int limit = HelperUtil.toInt(filters.get("limit"), 50);
        sql.append(" ORDER BY created_at DESC LIMIT ?");
        params.add(limit);
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getSettings() {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT \"key\", \"value\" FROM hospital_settings");
        Map<String, Object> settings = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            settings.put(String.valueOf(r.get("key")), r.get("value"));
        }
        return settings;
    }

    public Map<String, Object> updateSettings(Map<String, Object> data, AuthUser user) {
        for (Map.Entry<String, Object> e : data.entrySet()) {
            if (e.getValue() != null) {
                String val = String.valueOf(e.getValue());
                int updated = jdbc.update("UPDATE hospital_settings SET \"value\" = ? WHERE \"key\" = ?", val, e.getKey());
                if (updated == 0) {
                    jdbc.update("INSERT INTO hospital_settings (\"key\", \"value\", description) VALUES (?, ?, '')", e.getKey(), val);
                }
            }
        }
        audit.log(user, "SETTINGS_UPDATED", MODULE_ADMIN, "Hospital general settings updated");
        return getSettings();
    }

    public List<Map<String, Object>> getBeds(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM beds WHERE 1=1");
        List<Object> params = new ArrayList<>();
        HelperUtil.addEq(sql, params, KEY_STATUS, filters.get(KEY_STATUS));
        HelperUtil.addEq(sql, params, KEY_WARD_TYPE, filters.get(KEY_WARD_TYPE));
        HelperUtil.addEq(sql, params, KEY_DEPT_ID, filters.get(KEY_DEPT_ID));
        sql.append(" ORDER BY room_number ASC, bed_number ASC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> createBed(Map<String, Object> data, AuthUser user) {
        String roomNumber = HelperUtil.str(data, "room_number", "");
        String bedNumber = HelperUtil.str(data, "bed_number", "");
        if (HelperUtil.isBlank(roomNumber) || HelperUtil.isBlank(bedNumber)) {
            throw new ApiException("Room number and bed number are required");
        }
        String deptId = HelperUtil.strOrNull(data, KEY_DEPT_ID);
        String deptName = lookup.resolveDepartmentName(deptId, false);
        String wardType = HelperUtil.str(data, KEY_WARD_TYPE, "General");
        double rate = HelperUtil.toDouble(data.get(KEY_DAILY_RATE), 150.0);
        String bedId = HelperUtil.generateId("BED");

        jdbc.update("""
                INSERT INTO beds (id, room_number, bed_number, department_id, department_name, ward_type, status, daily_rate)
                VALUES (?, ?, ?, ?, ?, ?, 'available', ?)
                """, bedId, roomNumber, bedNumber, deptId, deptName, wardType, rate);

        audit.log(user, "BED_CREATED", MODULE_ADMIN, "Bed " + roomNumber + "-" + bedNumber + " created in " + wardType);
        return jdbc.queryForMap(SQL_BED_BY_ID, bedId);
    }

    public Map<String, Object> updateBed(String id, Map<String, Object> data, AuthUser user) {
        List<Map<String, Object>> list = jdbc.queryForList(SQL_BED_BY_ID, id);
        if (list.isEmpty()) throw new ApiException(404, "Bed '" + id + "' not found");
        Map<String, Object> bed = list.get(0);

        String status = nonNullString(data, bed, KEY_STATUS);
        double rate = HelperUtil.toDouble(nonNullValue(data, bed, KEY_DAILY_RATE), 150.0);
        String wardType = nonNullString(data, bed, KEY_WARD_TYPE);

        jdbc.update("UPDATE beds SET status = ?, daily_rate = ?, ward_type = ? WHERE id = ?", status, rate, wardType, id);
        audit.log(user, "BED_UPDATED", MODULE_ADMIN, "Bed " + bed.get("room_number") + "-" + bed.get("bed_number") + " updated status to " + status);
        return jdbc.queryForMap(SQL_BED_BY_ID, id);
    }

    public List<Map<String, Object>> getUsers() {
        return jdbc.queryForList(
                "SELECT id, email, name, role, phone, is_active, must_change_password, password_changed_at, created_at, updated_at FROM users ORDER BY role ASC, name ASC");
    }

    public Map<String, Object> createUser(Map<String, Object> userData, AuthUser adminUser) {
        String email = HelperUtil.str(userData, "email", "").trim();
        String password = HelperUtil.str(userData, "password", "");
        String name = HelperUtil.str(userData, "name", "").trim();
        String role = HelperUtil.str(userData, "role", "patient").trim();
        String phone = HelperUtil.str(userData, "phone", "");

        if (HelperUtil.isBlank(email) || HelperUtil.isBlank(password) || HelperUtil.isBlank(name)) {
            throw new ApiException("Email, password, and full name are required");
        }
        List<Map<String, Object>> existing = jdbc.queryForList("SELECT id FROM users WHERE LOWER(email) = LOWER(?)", email);
        if (!existing.isEmpty()) {
            throw new ApiException("User with email '" + email + "' already exists");
        }
        if (!ALLOWED_ROLES.contains(role)) {
            throw new ApiException("Invalid role: " + role + ". Allowed roles: " + String.join(", ", ALLOWED_ROLES));
        }

        String userId = HelperUtil.generateId("USR");
        String passwordHash = ScryptUtil.hashPassword(password);
        String now = HelperUtil.nowUtc();
        int mustChange = "patient".equals(role) ? 0 : 1;

        jdbc.update("""
                INSERT INTO users (id, email, password_hash, name, role, phone, is_active, must_change_password, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?, ?)
                """, userId, email.toLowerCase(Locale.ROOT), passwordHash, name, role, phone, mustChange, now, now);

        jdbc.update("""
                INSERT INTO biometric_credentials (id, user_id, credential_id, device_name, created_at)
                VALUES (?, ?, ?, 'Hospital Biometric Terminal', ?)
                """, HelperUtil.generateId("BIO"), userId, "fp-" + userId, now);

        audit.log(adminUser, "ADMIN_USER_CREATED", MODULE_ADMIN,
                "Administrator created new user " + email + " with role '" + role + "'" + (mustChange == 1 ? " (first-login password change required)" : ""));
        return jdbc.queryForMap(
                "SELECT id, email, name, role, phone, is_active, must_change_password, password_changed_at, created_at FROM users WHERE id = ?", userId);
    }

    public Map<String, Object> resetUserPassword(String userId, String requestedTempPassword, AuthUser adminUser) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT id, email, name, role FROM users WHERE id = ?", userId);
        if (list.isEmpty()) throw new ApiException(404, "User '" + userId + "' not found");
        Map<String, Object> targetUser = list.get(0);

        String tempPassword = HelperUtil.isBlank(requestedTempPassword) ? generateTempPassword() : requestedTempPassword.trim();
        if (tempPassword.length() < 6) {
            throw new ApiException("Temporary password must be at least 6 characters long");
        }

        String now = HelperUtil.nowUtc();
        jdbc.update("UPDATE users SET password_hash = ?, must_change_password = 1, password_changed_at = NULL, updated_at = ? WHERE id = ?",
                ScryptUtil.hashPassword(tempPassword), now, userId);

        audit.log(adminUser, "ADMIN_TEMP_PASSWORD_RESET", MODULE_ADMIN,
                "Administrator issued a temporary password for " + targetUser.get("email") + " (new password required on next login)");

        Map<String, Object> safeUser = jdbc.queryForMap(
                "SELECT id, email, name, role, phone, is_active, must_change_password, password_changed_at, created_at FROM users WHERE id = ?", userId);
        return Map.of("success", true, "temp_password", tempPassword, "user", safeUser);
    }

    private String generateTempPassword() {
        StringBuilder sb = new StringBuilder("HMS-");
        for (int i = 0; i < 8; i++) {
            sb.append(TEMP_PASS_CHARS.charAt(TEMP_PASS_RANDOM.nextInt(TEMP_PASS_CHARS.length())));
        }
        return sb.toString();
    }

    public Map<String, Object> toggleUserStatus(String userId, boolean isActive, AuthUser currentUser) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM users WHERE id = ?", userId);
        if (list.isEmpty()) throw new ApiException(404, "User '" + userId + "' not found");
        Map<String, Object> targetUser = list.get(0);

        if (currentUser != null && userId.equals(currentUser.id())) {
            throw new ApiException("You cannot deactivate your own account");
        }

        int flag = isActive ? 1 : 0;
        jdbc.update("UPDATE users SET is_active = ?, updated_at = ? WHERE id = ?", flag, HelperUtil.nowUtc(), userId);

        audit.log(currentUser, isActive ? "USER_ACTIVATED" : "USER_DEACTIVATED", MODULE_ADMIN,
                "User account " + targetUser.get("email") + (isActive ? " activated" : " deactivated"));

        return Map.of("success", true, "is_active", flag);
    }

    private static Object nonNullValue(Map<String, Object> data, Map<String, Object> existing, String key) {
        return data.containsKey(key) && data.get(key) != null ? data.get(key) : existing.get(key);
    }

    private static String nonNullString(Map<String, Object> data, Map<String, Object> existing, String key) {
        return String.valueOf(nonNullValue(data, existing, key));
    }
}
