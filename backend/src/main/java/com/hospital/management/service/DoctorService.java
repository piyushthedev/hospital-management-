package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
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
    private static final String KEY_DEPT_ID = "department_id";
    private static final String KEY_AVAIL = "availability_status";
    private static final String KEY_EMAIL = "email";
    private static final String KEY_SPEC = "specialization";
    private static final String KEY_PHONE = "phone";
    private static final String KEY_QUAL = "qualification";
    private static final String KEY_EXP = "experience_years";
    private static final String KEY_FEE = "consultation_fee";
    private static final String KEY_SCHEDULE_DAYS = "schedule_days";
    private static final String KEY_SHIFT_HOURS = "shift_hours";
    private static final String KEY_ROOM = "room_number";
    private static final String MODULE_DOCTORS = "doctors";
    private static final String DOC_PREFIX = "Doctor ";
    private static final String DOC_ID_PREFIX = "Doctor with ID '";
    private static final String NOT_FOUND_SUFFIX = "' not found";

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final EntityLookupService lookup;

    public DoctorService(JdbcTemplate jdbc, AuditService audit, EntityLookupService lookup) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.lookup = lookup;
    }

    public List<Map<String, Object>> getAll(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM doctors WHERE 1=1");
        List<Object> params = new ArrayList<>();

        HelperUtil.addEq(sql, params, KEY_DEPT_ID, filters.get(KEY_DEPT_ID));
        HelperUtil.addEq(sql, params, KEY_AVAIL, filters.get(KEY_AVAIL));
        HelperUtil.addSearch(sql, params, filters.get("search"), "name", KEY_SPEC, KEY_QUAL);

        sql.append(" ORDER BY name ASC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM doctors WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, DOC_ID_PREFIX + id + NOT_FOUND_SUFFIX);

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
        String email = HelperUtil.str(data, KEY_EMAIL, "").trim();
        String deptId = HelperUtil.str(data, KEY_DEPT_ID, "").trim();
        String spec = HelperUtil.str(data, KEY_SPEC, "").trim();
        String lic = HelperUtil.str(data, "license_number", "").trim();

        if (HelperUtil.isBlank(name) || HelperUtil.isBlank(email) || HelperUtil.isBlank(deptId) || HelperUtil.isBlank(spec) || HelperUtil.isBlank(lic)) {
            throw new ApiException("Name, email, department, specialization, and license number are required");
        }

        String deptName = lookup.resolveDepartmentName(deptId, true);
        List<Map<String, Object>> existingLic = jdbc.queryForList("SELECT id FROM doctors WHERE license_number = ?", lic);
        if (!existingLic.isEmpty()) throw new ApiException("Doctor with license number '" + lic + "' already registered");

        String phone = HelperUtil.str(data, KEY_PHONE, "");
        String now = HelperUtil.nowUtc();
        String userId = lookup.resolveOrCreateUser(
                email, name, phone, "doctor",
                Boolean.TRUE.equals(data.get("create_user_account")),
                HelperUtil.str(data, "initial_password", "Doctor123!"),
                now
        );

        String doctorId = HelperUtil.generateId("DOC");
        jdbc.update("""
                INSERT INTO doctors (
                  id, user_id, name, email, phone, department_id, department_name,
                  specialization, license_number, qualification, experience_years,
                  consultation_fee, availability_status, schedule_days, shift_hours, room_number, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'available', ?, ?, ?, ?)
                """,
                doctorId, userId, name, email, phone, deptId, deptName, spec, lic,
                HelperUtil.str(data, KEY_QUAL, ""),
                HelperUtil.toInt(data.get(KEY_EXP), 0),
                HelperUtil.toDouble(data.get(KEY_FEE), 50.0),
                HelperUtil.str(data, KEY_SCHEDULE_DAYS, "Mon,Tue,Wed,Thu,Fri"),
                HelperUtil.str(data, KEY_SHIFT_HOURS, "09:00 - 17:00"),
                HelperUtil.str(data, KEY_ROOM, ""),
                now
        );

        audit.log(user, "DOCTOR_REGISTERED", MODULE_DOCTORS, DOC_PREFIX + name + " (" + doctorId + ") added to " + deptName);
        return getById(doctorId);
    }

    public Map<String, Object> update(String id, Map<String, Object> data, AuthUser user) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM doctors WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, DOC_ID_PREFIX + id + NOT_FOUND_SUFFIX);
        Map<String, Object> existing = list.get(0);

        String deptId = resolveUpdatedDeptId(data, existing);
        String deptName = HelperUtil.str(existing, "department_name", "");
        if (!deptId.equals(existing.get(KEY_DEPT_ID))) {
            deptName = lookup.resolveDepartmentName(deptId, true);
        }

        String name = String.valueOf(HelperUtil.valOr(data, existing, "name"));
        int experienceYears = HelperUtil.toInt(HelperUtil.valOr(data, existing, KEY_EXP), 0);
        double consultationFee = HelperUtil.toDouble(HelperUtil.valOr(data, existing, KEY_FEE), 50.0);

        jdbc.update("""
                UPDATE doctors SET
                  name = ?, email = ?, phone = ?, department_id = ?, department_name = ?,
                  specialization = ?, qualification = ?, experience_years = ?,
                  consultation_fee = ?, availability_status = ?, schedule_days = ?,
                  shift_hours = ?, room_number = ?
                WHERE id = ?
                """,
                name,
                HelperUtil.valOr(data, existing, KEY_EMAIL),
                HelperUtil.valOr(data, existing, KEY_PHONE),
                deptId, deptName,
                HelperUtil.valOr(data, existing, KEY_SPEC),
                HelperUtil.valOr(data, existing, KEY_QUAL),
                experienceYears, consultationFee,
                HelperUtil.valOr(data, existing, KEY_AVAIL),
                HelperUtil.valOr(data, existing, KEY_SCHEDULE_DAYS),
                HelperUtil.valOr(data, existing, KEY_SHIFT_HOURS),
                HelperUtil.valOr(data, existing, KEY_ROOM),
                id
        );

        audit.log(user, "DOCTOR_UPDATED", MODULE_DOCTORS, DOC_PREFIX + name + " (" + id + ") profile updated");
        return getById(id);
    }

    public Map<String, Object> updateAvailability(String id, String status, AuthUser user) {
        if (!VALID_STATUSES.contains(status)) {
            throw new ApiException("Invalid status: " + status + ". Must be one of: " + String.join(", ", VALID_STATUSES));
        }
        List<Map<String, Object>> docs = jdbc.queryForList("SELECT name FROM doctors WHERE id = ?", id);
        if (docs.isEmpty()) throw new ApiException(404, DOC_ID_PREFIX + id + NOT_FOUND_SUFFIX);

        jdbc.update("UPDATE doctors SET availability_status = ? WHERE id = ?", status, id);
        audit.log(user, "DOCTOR_AVAILABILITY_CHANGED", MODULE_DOCTORS, DOC_PREFIX + docs.get(0).get("name") + " status updated to " + status);
        return Map.of("id", id, KEY_AVAIL, status);
    }

    public Map<String, Object> getSchedule(String id, String dateStr) {
        List<Map<String, Object>> docs = jdbc.queryForList("SELECT id, name, schedule_days, shift_hours FROM doctors WHERE id = ?", id);
        if (docs.isEmpty()) throw new ApiException(404, DOC_ID_PREFIX + id + NOT_FOUND_SUFFIX);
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
        if (docs.isEmpty()) throw new ApiException(404, DOC_ID_PREFIX + id + NOT_FOUND_SUFFIX);
        String name = String.valueOf(docs.get(0).get("name"));

        Long pending = jdbc.queryForObject("""
                SELECT COUNT(*) FROM appointments
                WHERE doctor_id = ? AND appointment_date >= ? AND status IN ('scheduled', 'confirmed')
                """, Long.class, id, HelperUtil.todayUtc());
        if (pending != null && pending > 0) {
            throw new ApiException("Cannot delete doctor with " + pending + " upcoming appointment(s). Reassign or cancel them first.");
        }

        jdbc.update("DELETE FROM doctors WHERE id = ?", id);
        audit.log(user, "DOCTOR_DELETED", MODULE_DOCTORS, DOC_PREFIX + name + " (" + id + ") removed");
        return Map.of("success", true, "message", DOC_PREFIX + name + " removed successfully");
    }

    private static String resolveUpdatedDeptId(Map<String, Object> data, Map<String, Object> existing) {
        Object candidate = data.get(KEY_DEPT_ID);
        return data.containsKey(KEY_DEPT_ID) && candidate != null
                ? String.valueOf(candidate)
                : String.valueOf(existing.get(KEY_DEPT_ID));
    }
}
