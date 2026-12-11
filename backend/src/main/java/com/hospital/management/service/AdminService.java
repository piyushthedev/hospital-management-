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
public class AdminService {

    private static final Set<String> ALLOWED_ROLES = Set.of("admin", "doctor", "staff", "patient", "accountant");

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public AdminService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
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

        long bedTotal = HelperUtil.toLong(bedStats.get("total"), 0);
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
                "total", HelperUtil.toLong(patientStats.get("total"), 0),
                "admitted", HelperUtil.toLong(patientStats.get("admitted"), 0),
                "outpatient", HelperUtil.toLong(patientStats.get("outpatient"), 0)
        ));
        metrics.put("doctors", Map.of(
                "total", HelperUtil.toLong(doctorStats.get("total"), 0),
                "available", HelperUtil.toLong(doctorStats.get("available"), 0),
                "in_consultation", HelperUtil.toLong(doctorStats.get("in_consultation"), 0)
        ));
        metrics.put("staff_total", staffCount != null ? staffCount : 0L);
        metrics.put("departments_total", departmentCount != null ? departmentCount : 0L);
        metrics.put("beds", Map.of(
                "total", bedTotal,
                "occupied", bedOccupied,
                "available", HelperUtil.toLong(bedStats.get("available"), 0),
                "maintenance", HelperUtil.toLong(bedStats.get("maintenance"), 0),
                "occupancy_rate", occupancyRate
        ));
        metrics.put("today_appointments", Map.of(
                "total", HelperUtil.toLong(todayApts.get("total"), 0),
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
        if (!HelperUtil.isBlank(filters.get("module"))) {
            sql.append(" AND module = ?");
            params.add(filters.get("module"));
        }
        if (!HelperUtil.isBlank(filters.get("action"))) {
            sql.append(" AND action = ?");
            params.add(filters.get("action"));
        }
        if (!HelperUtil.isBlank(filters.get("user_id"))) {
            sql.append(" AND user_id = ?");
            params.add(filters.get("user_id"));
        }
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
        audit.log(user, "SETTINGS_UPDATED", "admin", "Hospital general settings updated");
        return getSettings();
    }

    public List<Map<String, Object>> getBeds(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM beds WHERE 1=1");
        List<Object> params = new ArrayList<>();
        if (!HelperUtil.isBlank(filters.get("status"))) {
            sql.append(" AND status = ?");
            params.add(filters.get("status"));
        }
        if (!HelperUtil.isBlank(filters.get("ward_type"))) {
            sql.append(" AND ward_type = ?");
            params.add(filters.get("ward_type"));
        }
        if (!HelperUtil.isBlank(filters.get("department_id"))) {
            sql.append(" AND department_id = ?");
            params.add(filters.get("department_id"));
        }
        sql.append(" ORDER BY room_number ASC, bed_number ASC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> createBed(Map<String, Object> data, AuthUser user) {
        String roomNumber = HelperUtil.str(data, "room_number", "");
        String bedNumber = HelperUtil.str(data, "bed_number", "");
        if (HelperUtil.isBlank(roomNumber) || HelperUtil.isBlank(bedNumber)) {
            throw new ApiException("Room number and bed number are required");
        }
        String deptId = HelperUtil.strOrNull(data, "department_id");
        String deptName = null;
        if (!HelperUtil.isBlank(deptId)) {
            List<Map<String, Object>> depts = jdbc.queryForList("SELECT name FROM departments WHERE id = ?", deptId);
            if (!depts.isEmpty()) deptName = String.valueOf(depts.get(0).get("name"));
        }
        String wardType = HelperUtil.str(data, "ward_type", "General");
        double rate = HelperUtil.toDouble(data.get("daily_rate"), 150.0);
        String bedId = HelperUtil.generateId("BED");

        jdbc.update("""
                INSERT INTO beds (id, room_number, bed_number, department_id, department_name, ward_type, status, daily_rate)
                VALUES (?, ?, ?, ?, ?, ?, 'available', ?)
                """, bedId, roomNumber, bedNumber, deptId, deptName, wardType, rate);

        audit.log(user, "BED_CREATED", "admin", "Bed " + roomNumber + "-" + bedNumber + " created in " + wardType);
        return jdbc.queryForMap("SELECT * FROM beds WHERE id = ?", bedId);
    }

    public Map<String, Object> updateBed(String id, Map<String, Object> data, AuthUser user) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM beds WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Bed '" + id + "' not found");
        Map<String, Object> bed = list.get(0);

        String status = data.containsKey("status") && data.get("status") != null ? String.valueOf(data.get("status")) : String.valueOf(bed.get("status"));
        double rate = data.containsKey("daily_rate") && data.get("daily_rate") != null ? HelperUtil.toDouble(data.get("daily_rate"), 150.0) : HelperUtil.toDouble(bed.get("daily_rate"), 150.0);
        String wardType = data.containsKey("ward_type") && data.get("ward_type") != null ? String.valueOf(data.get("ward_type")) : String.valueOf(bed.get("ward_type"));

        jdbc.update("UPDATE beds SET status = ?, daily_rate = ?, ward_type = ? WHERE id = ?", status, rate, wardType, id);
        audit.log(user, "BED_UPDATED", "admin", "Bed " + bed.get("room_number") + "-" + bed.get("bed_number") + " updated status to " + status);
        return jdbc.queryForMap("SELECT * FROM beds WHERE id = ?", id);
    }

    public List<Map<String, Object>> getUsers() {
        return jdbc.queryForList("SELECT id, email, name, role, phone, is_active, created_at, updated_at FROM users ORDER BY role ASC, name ASC");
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

        jdbc.update("""
                INSERT INTO users (id, email, password_hash, name, role, phone, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?)
                """, userId, email.toLowerCase(), passwordHash, name, role, phone, now, now);

        jdbc.update("""
                INSERT INTO biometric_credentials (id, user_id, credential_id, device_name, created_at)
                VALUES (?, ?, ?, 'Hospital Biometric Terminal', ?)
                """, HelperUtil.generateId("BIO"), userId, "fp-" + userId, now);

        audit.log(adminUser, "ADMIN_USER_CREATED", "admin", "Administrator created new user " + email + " with role '" + role + "'");
        return jdbc.queryForMap("SELECT id, email, name, role, phone, is_active, created_at FROM users WHERE id = ?", userId);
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

        audit.log(currentUser, isActive ? "USER_ACTIVATED" : "USER_DEACTIVATED", "admin",
                "User account " + targetUser.get("email") + (isActive ? " activated" : " deactivated"));

        return Map.of("success", true, "is_active", flag);
    }
}
