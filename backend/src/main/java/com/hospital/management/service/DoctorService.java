package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import com.hospital.management.security.ScryptUtil;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class DoctorService {

    private static final Set<String> VALID_STATUSES = Set.of("available", "in_consultation", "on_leave", "off_duty");
    private static final List<String> STANDARD_SLOTS = List.of(
            "09:00 AM - 09:30 AM", "09:30 AM - 10:00 AM", "10:00 AM - 10:30 AM", "10:30 AM - 11:00 AM",
            "11:00 AM - 11:30 AM", "11:30 AM - 12:00 PM", "02:00 PM - 02:30 PM", "02:30 PM - 03:00 PM",
            "03:00 PM - 03:30 PM", "03:30 PM - 04:00 PM", "04:00 PM - 04:30 PM"
    );

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public DoctorService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public List<Map<String, Object>> getAll(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM doctors WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (!HelperUtil.isBlank(filters.get("department_id"))) {
            sql.append(" AND department_id = ?");
            params.add(filters.get("department_id"));
        }
        if (!HelperUtil.isBlank(filters.get("availability_status"))) {
            sql.append(" AND availability_status = ?");
            params.add(filters.get("availability_status"));
        }
        if (!HelperUtil.isBlank(filters.get("search"))) {
            sql.append(" AND (LOWER(name) LIKE LOWER(?) OR LOWER(specialization) LIKE LOWER(?) OR LOWER(COALESCE(qualification,'')) LIKE LOWER(?))");
            String term = "%" + filters.get("search") + "%";
            params.add(term); params.add(term); params.add(term);
        }

        sql.append(" ORDER BY name ASC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM doctors WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Doctor with ID '" + id + "' not found");

        Map<String, Object> doctor = new LinkedHashMap<>(list.get(0));
        List<Map<String, Object>> appointments = jdbc.queryForList("""
                SELECT a.*, p.blood_group, p.phone as patient_phone
                FROM appointments a
                LEFT JOIN patients p ON a.patient_id = p.id
                WHERE a.doctor_id = ?
                ORDER BY a.appointment_date DESC, a.time_slot ASC
                LIMIT 20
                """, id);
        doctor.put("appointments", appointments);
        return doctor;
    }

    public Map<String, Object> create(Map<String, Object> data, AuthUser user) {
        String name = HelperUtil.str(data, "name", "").trim();
        String email = HelperUtil.str(data, "email", "").trim();
        String deptId = HelperUtil.str(data, "department_id", "").trim();
        String spec = HelperUtil.str(data, "specialization", "").trim();
        String lic = HelperUtil.str(data, "license_number", "").trim();

        if (HelperUtil.isBlank(name) || HelperUtil.isBlank(email) || HelperUtil.isBlank(deptId) || HelperUtil.isBlank(spec) || HelperUtil.isBlank(lic)) {
            throw new ApiException("Name, email, department, specialization, and license number are required");
        }

        List<Map<String, Object>> depts = jdbc.queryForList("SELECT name FROM departments WHERE id = ?", deptId);
        if (depts.isEmpty()) throw new ApiException(404, "Department '" + deptId + "' not found");
        String deptName = String.valueOf(depts.get(0).get("name"));

        List<Map<String, Object>> existingLic = jdbc.queryForList("SELECT id FROM doctors WHERE license_number = ?", lic);
        if (!existingLic.isEmpty()) throw new ApiException("Doctor with license number '" + lic + "' already registered");

        String phone = HelperUtil.str(data, "phone", "");
        String now = HelperUtil.nowUtc();
        String userId = null;
        List<Map<String, Object>> existingUsers = jdbc.queryForList("SELECT id FROM users WHERE LOWER(email) = LOWER(?)", email);
        if (!existingUsers.isEmpty()) {
            userId = String.valueOf(existingUsers.get(0).get("id"));
        } else if (Boolean.TRUE.equals(data.get("create_user_account"))) {
            userId = HelperUtil.generateId("USR");
            String initPass = HelperUtil.str(data, "initial_password", "Doctor123!");
            jdbc.update("""
                    INSERT INTO users (id, email, password_hash, name, role, phone, is_active, created_at, updated_at)
                    VALUES (?, ?, ?, ?, 'doctor', ?, 1, ?, ?)
                    """, userId, email, ScryptUtil.hashPassword(initPass), name, phone, now, now);
        }

        String doctorId = HelperUtil.generateId("DOC");
        jdbc.update("""
                INSERT INTO doctors (
                  id, user_id, name, email, phone, department_id, department_name,
                  specialization, license_number, qualification, experience_years,
                  consultation_fee, availability_status, schedule_days, shift_hours, room_number, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'available', ?, ?, ?, ?)
                """,
                doctorId, userId, name, email, phone, deptId, deptName, spec, lic,
                HelperUtil.str(data, "qualification", ""),
                HelperUtil.toInt(data.get("experience_years"), 0),
                HelperUtil.toDouble(data.get("consultation_fee"), 50.0),
                HelperUtil.str(data, "schedule_days", "Mon,Tue,Wed,Thu,Fri"),
                HelperUtil.str(data, "shift_hours", "09:00 - 17:00"),
                HelperUtil.str(data, "room_number", ""),
                now
        );

        audit.log(user, "DOCTOR_REGISTERED", "doctors", "Doctor " + name + " (" + doctorId + ") added to " + deptName);
        return getById(doctorId);
    }

    public Map<String, Object> update(String id, Map<String, Object> data, AuthUser user) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM doctors WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Doctor with ID '" + id + "' not found");
        Map<String, Object> existing = list.get(0);

        String deptId = data.containsKey("department_id") && data.get("department_id") != null
                ? String.valueOf(data.get("department_id")) : String.valueOf(existing.get("department_id"));
        String deptName = HelperUtil.str(existing, "department_name", "");
        if (!deptId.equals(existing.get("department_id"))) {
            List<Map<String, Object>> depts = jdbc.queryForList("SELECT name FROM departments WHERE id = ?", deptId);
            if (depts.isEmpty()) throw new ApiException(404, "Department '" + deptId + "' not found");
            deptName = String.valueOf(depts.get(0).get("name"));
        }

        String name = data.containsKey("name") ? String.valueOf(data.get("name")) : String.valueOf(existing.get("name"));
        jdbc.update("""
                UPDATE doctors SET
                  name = ?, email = ?, phone = ?, department_id = ?, department_name = ?,
                  specialization = ?, qualification = ?, experience_years = ?,
                  consultation_fee = ?, availability_status = ?, schedule_days = ?,
                  shift_hours = ?, room_number = ?
                WHERE id = ?
                """,
                name,
                data.containsKey("email") ? data.get("email") : existing.get("email"),
                data.containsKey("phone") ? data.get("phone") : existing.get("phone"),
                deptId, deptName,
                data.containsKey("specialization") ? data.get("specialization") : existing.get("specialization"),
                data.containsKey("qualification") ? data.get("qualification") : existing.get("qualification"),
                data.containsKey("experience_years") ? HelperUtil.toInt(data.get("experience_years"), 0) : HelperUtil.toInt(existing.get("experience_years"), 0),
                data.containsKey("consultation_fee") ? HelperUtil.toDouble(data.get("consultation_fee"), 50.0) : HelperUtil.toDouble(existing.get("consultation_fee"), 50.0),
                data.containsKey("availability_status") ? data.get("availability_status") : existing.get("availability_status"),
                data.containsKey("schedule_days") ? data.get("schedule_days") : existing.get("schedule_days"),
                data.containsKey("shift_hours") ? data.get("shift_hours") : existing.get("shift_hours"),
                data.containsKey("room_number") ? data.get("room_number") : existing.get("room_number"),
                id
        );

        audit.log(user, "DOCTOR_UPDATED", "doctors", "Doctor " + name + " (" + id + ") profile updated");
        return getById(id);
    }

    public Map<String, Object> updateAvailability(String id, String status, AuthUser user) {
        if (!VALID_STATUSES.contains(status)) {
            throw new ApiException("Invalid status: " + status + ". Must be one of: " + String.join(", ", VALID_STATUSES));
        }
        List<Map<String, Object>> docs = jdbc.queryForList("SELECT name FROM doctors WHERE id = ?", id);
        if (docs.isEmpty()) throw new ApiException(404, "Doctor with ID '" + id + "' not found");

        jdbc.update("UPDATE doctors SET availability_status = ? WHERE id = ?", status, id);
        audit.log(user, "DOCTOR_AVAILABILITY_CHANGED", "doctors", "Doctor " + docs.get(0).get("name") + " status updated to " + status);
        return Map.of("id", id, "availability_status", status);
    }

    public Map<String, Object> getSchedule(String id, String dateStr) {
        List<Map<String, Object>> docs = jdbc.queryForList("SELECT id, name, schedule_days, shift_hours FROM doctors WHERE id = ?", id);
        if (docs.isEmpty()) throw new ApiException(404, "Doctor with ID '" + id + "' not found");
        Map<String, Object> doc = docs.get(0);

        String targetDate = HelperUtil.isBlank(dateStr) ? HelperUtil.todayUtc() : dateStr;
        List<Map<String, Object>> apts = jdbc.queryForList("""
                SELECT id, patient_name, time_slot, status, type
                FROM appointments
                WHERE doctor_id = ? AND appointment_date = ? AND status != 'cancelled'
                ORDER BY time_slot ASC
                """, id, targetDate);

        Map<String, Map<String, Object>> booked = new HashMap<>();
        for (Map<String, Object> a : apts) {
            booked.put(String.valueOf(a.get("time_slot")), a);
        }

        List<Map<String, Object>> schedule = new ArrayList<>();
        for (String slot : STANDARD_SLOTS) {
            Map<String, Object> apt = booked.get(slot);
            Map<String, Object> entry = new LinkedHashMap<>();
            entry.put("time_slot", slot);
            entry.put("is_available", apt == null);
            entry.put("appointment", apt);
            schedule.add(entry);
        }

        return Map.of("doctor_id", id, "doctor_name", doc.get("name"), "date", targetDate, "schedule", schedule);
    }

    public Map<String, Object> delete(String id, AuthUser user) {
        List<Map<String, Object>> docs = jdbc.queryForList("SELECT name FROM doctors WHERE id = ?", id);
        if (docs.isEmpty()) throw new ApiException(404, "Doctor with ID '" + id + "' not found");
        String name = String.valueOf(docs.get(0).get("name"));

        Long pending = jdbc.queryForObject("""
                SELECT COUNT(*) FROM appointments
                WHERE doctor_id = ? AND appointment_date >= ? AND status IN ('scheduled', 'confirmed')
                """, Long.class, id, HelperUtil.todayUtc());
        if (pending != null && pending > 0) {
            throw new ApiException("Cannot delete doctor with " + pending + " upcoming appointment(s). Reassign or cancel them first.");
        }

        jdbc.update("DELETE FROM doctors WHERE id = ?", id);
        audit.log(user, "DOCTOR_DELETED", "doctors", "Doctor " + name + " (" + id + ") removed");
        return Map.of("success", true, "message", "Doctor " + name + " removed successfully");
    }
}
