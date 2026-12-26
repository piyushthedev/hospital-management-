package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AppointmentService {

    private static final Set<String> VALID_STATUSES = Set.of("scheduled", "confirmed", "in_progress", "completed", "cancelled", "no_show");
    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
            "scheduled", Set.of("scheduled", "confirmed", "in_progress", "completed", "cancelled", "no_show"),
            "confirmed", Set.of("confirmed", "in_progress", "completed", "cancelled", "no_show"),
            "in_progress", Set.of("in_progress", "completed", "cancelled"),
            "completed", Set.of("completed"),
            "cancelled", Set.of("cancelled"),
            "no_show", Set.of("no_show", "scheduled")
    );
    private static final Pattern PAT_PATTERN = Pattern.compile("PAT-[A-Za-z0-9-]+");
    private static final Pattern DOC_PATTERN = Pattern.compile("DOC-[A-Za-z0-9-]+");
    private static final String KEY_DOCTOR_ID = "doctor_id";
    private static final String KEY_PATIENT_ID = "patient_id";
    private static final String KEY_DEPT_ID = "department_id";
    private static final String KEY_APPOINTMENT_DATE = "appointment_date";
    private static final String KEY_NOTES = "notes";
    private static final String MODULE_APPOINTMENTS = "appointments";
    private static final String NOT_FOUND_SUFFIX = "' not found";

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final BillingService billingService;

    public AppointmentService(JdbcTemplate jdbc, AuditService audit, BillingService billingService) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.billingService = billingService;
    }

    public List<Map<String, Object>> getAll(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM appointments WHERE 1=1");
        List<Object> params = new ArrayList<>();

        HelperUtil.addEq(sql, params, KEY_DOCTOR_ID, filters.get(KEY_DOCTOR_ID));
        HelperUtil.addEq(sql, params, KEY_PATIENT_ID, filters.get(KEY_PATIENT_ID));
        HelperUtil.addEq(sql, params, KEY_DEPT_ID, filters.get(KEY_DEPT_ID));
        HelperUtil.addEq(sql, params, KEY_APPOINTMENT_DATE, filters.get("date"));
        HelperUtil.addEq(sql, params, "status", filters.get("status"));

        sql.append(" ORDER BY appointment_date DESC, time_slot ASC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM appointments WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Appointment with ID '" + id + NOT_FOUND_SUFFIX);
        return list.get(0);
    }

    public Map<String, Object> create(Map<String, Object> data, AuthUser user) {
        String patientInput = HelperUtil.str(data, KEY_PATIENT_ID, "").trim();
        String doctorInput = HelperUtil.str(data, KEY_DOCTOR_ID, "").trim();
        String appointmentDate = normalizeDate(HelperUtil.str(data, KEY_APPOINTMENT_DATE, "").trim());
        String timeSlot = HelperUtil.str(data, "time_slot", "").trim();

        if (HelperUtil.isBlank(patientInput) || HelperUtil.isBlank(doctorInput) || HelperUtil.isBlank(appointmentDate) || HelperUtil.isBlank(timeSlot)) {
            throw new ApiException("Patient, doctor, appointment date, and time slot are required");
        }

        Map<String, Object> patient = resolvePatient(patientInput);
        if (patient.isEmpty()) throw new ApiException(404, "Patient '" + patientInput + NOT_FOUND_SUFFIX);

        Map<String, Object> doctor = resolveDoctor(doctorInput);
        if (doctor.isEmpty()) throw new ApiException(404, "Doctor '" + doctorInput + NOT_FOUND_SUFFIX);

        String docId = String.valueOf(doctor.get("id"));
        List<Map<String, Object>> conflict = jdbc.queryForList("""
                SELECT id, patient_name FROM appointments
                WHERE doctor_id = ? AND appointment_date = ? AND time_slot = ? AND status NOT IN ('cancelled', 'no_show')
                """, docId, appointmentDate, timeSlot);
        if (!conflict.isEmpty()) {
            throw new ApiException("Doctor " + doctor.get("name") + " already has a confirmed appointment at " + timeSlot + " on " + appointmentDate);
        }

        String aptId = HelperUtil.generateId("APT");
        String reason = HelperUtil.str(data, "reason", "Routine Consultation");
        String type = HelperUtil.str(data, "type", "general_checkup");
        String notes = HelperUtil.str(data, KEY_NOTES, "");
        String now = HelperUtil.nowUtc();

        jdbc.update("""
                INSERT INTO appointments (
                  id, patient_id, patient_name, doctor_id, doctor_name,
                  department_id, department_name, appointment_date, time_slot,
                  reason, type, status, notes, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'scheduled', ?, ?, ?)
                """,
                aptId, patient.get("id"), patient.get("name"), docId, doctor.get("name"),
                doctor.get(KEY_DEPT_ID), doctor.get("department_name"),
                appointmentDate, timeSlot, reason, type, notes, now, now
        );

        audit.log(user, "APPOINTMENT_BOOKED", MODULE_APPOINTMENTS,
                "Appointment booked for " + patient.get("name") + " with " + doctor.get("name") + " on " + appointmentDate + " (" + timeSlot + ")");

        return getById(aptId);
    }

    public Map<String, Object> updateStatus(String id, String status, Map<String, Object> extras, AuthUser user) {
        if (!VALID_STATUSES.contains(status)) {
            throw new ApiException("Invalid status: " + status + ". Must be one of: " + String.join(", ", VALID_STATUSES));
        }
        Map<String, Object> apt = getById(id);
        String currentStatus = String.valueOf(apt.get("status"));
        Set<String> allowed = ALLOWED_TRANSITIONS.getOrDefault(currentStatus, VALID_STATUSES);
        if (!allowed.contains(status)) {
            throw new ApiException(400, "Invalid appointment status transition from '" + currentStatus + "' to '" + status + "'");
        }
        String notes = HelperUtil.str(extras, KEY_NOTES, "");
        String rxNotes = HelperUtil.str(extras, "prescription_notes", "");

        jdbc.update("""
                UPDATE appointments SET
                  status = ?,
                  notes = CASE WHEN ? != '' THEN ? ELSE notes END,
                  prescription_notes = CASE WHEN ? != '' THEN ? ELSE prescription_notes END,
                  updated_at = ?
                WHERE id = ?
                """, status, notes, notes, rxNotes, rxNotes, HelperUtil.nowUtc(), id);

        audit.log(user, "APPOINTMENT_STATUS_CHANGED", MODULE_APPOINTMENTS, "Appointment " + id + " status updated to " + status);

        if ("completed".equals(status)) {
            billingService.createAppointmentCompletionInvoice(
                    id,
                    String.valueOf(apt.get(KEY_PATIENT_ID)),
                    String.valueOf(apt.get("patient_name")),
                    String.valueOf(apt.get(KEY_DOCTOR_ID)),
                    String.valueOf(apt.get("doctor_name"))
            );
        }
        return getById(id);
    }

    public Map<String, Object> reschedule(String id, Map<String, Object> data, AuthUser user) {
        Map<String, Object> apt = getById(id);
        String currentStatus = String.valueOf(apt.get("status"));
        if (!Set.of("scheduled", "confirmed").contains(currentStatus)) {
            throw new ApiException(400, "Only scheduled or confirmed appointments can be rescheduled");
        }
        String newDate = HelperUtil.str(data, KEY_APPOINTMENT_DATE, "");
        String newSlot = HelperUtil.str(data, "time_slot", "");
        if (HelperUtil.isBlank(newDate) || HelperUtil.isBlank(newSlot)) {
            throw new ApiException("New date and time slot are required for rescheduling");
        }

        List<Map<String, Object>> conflict = jdbc.queryForList("""
                SELECT id FROM appointments
                WHERE doctor_id = ? AND appointment_date = ? AND time_slot = ? AND id != ? AND status NOT IN ('cancelled', 'no_show')
                """, apt.get(KEY_DOCTOR_ID), newDate, newSlot, id);
        if (!conflict.isEmpty()) {
            throw new ApiException("Doctor already has a booking for " + newSlot + " on " + newDate);
        }

        jdbc.update("UPDATE appointments SET appointment_date = ?, time_slot = ?, status = 'scheduled', updated_at = ? WHERE id = ?",
                newDate, newSlot, HelperUtil.nowUtc(), id);

        audit.log(user, "APPOINTMENT_RESCHEDULED", MODULE_APPOINTMENTS, "Appointment " + id + " rescheduled to " + newDate + " at " + newSlot);
        return getById(id);
    }

    public Map<String, Object> cancel(String id, String reason, AuthUser user) {
        String note = !HelperUtil.isBlank(reason) ? "Cancellation reason: " + reason : "";
        return updateStatus(id, "cancelled", Map.of(KEY_NOTES, note), user);
    }

    private static String normalizeDate(String appointmentDate) {
        if (!appointmentDate.contains("/")) {
            return appointmentDate;
        }
        String[] parts = appointmentDate.split("/");
        if (parts.length == 3 && parts[2].length() == 4) {
            String month = parts[1].length() == 1 ? "0" + parts[1] : parts[1];
            String day = parts[0].length() == 1 ? "0" + parts[0] : parts[0];
            return parts[2] + "-" + month + "-" + day;
        }
        return appointmentDate;
    }

    private Map<String, Object> resolvePatient(String input) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT id, name FROM patients WHERE id = ?", input);
        if (!list.isEmpty()) return list.get(0);

        Matcher m = PAT_PATTERN.matcher(input);
        if (m.find()) {
            list = jdbc.queryForList("SELECT id, name FROM patients WHERE id = ?", m.group());
            if (!list.isEmpty()) return list.get(0);
        }

        list = jdbc.queryForList("SELECT id, name FROM patients WHERE LOWER(name) = LOWER(?)", input);
        return list.isEmpty() ? Map.of() : list.get(0);
    }

    private Map<String, Object> resolveDoctor(String input) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT id, name, department_id, department_name, consultation_fee FROM doctors WHERE id = ?", input);
        if (!list.isEmpty()) return list.get(0);

        Matcher m = DOC_PATTERN.matcher(input);
        if (m.find()) {
            list = jdbc.queryForList("SELECT id, name, department_id, department_name, consultation_fee FROM doctors WHERE id = ?", m.group());
            if (!list.isEmpty()) return list.get(0);
        }

        list = jdbc.queryForList("SELECT id, name, department_id, department_name, consultation_fee FROM doctors WHERE LOWER(name) = LOWER(?)", input);
        if (!list.isEmpty()) return list.get(0);

        String clean = input.split("-")[0].trim();
        list = jdbc.queryForList("SELECT id, name, department_id, department_name, consultation_fee FROM doctors WHERE LOWER(name) LIKE LOWER(?)", "%" + clean + "%");
        return list.isEmpty() ? Map.of() : list.get(0);
    }
}
