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
    private static final Pattern PAT_PATTERN = Pattern.compile("PAT-[A-Za-z0-9-]+");
    private static final Pattern DOC_PATTERN = Pattern.compile("DOC-[A-Za-z0-9-]+");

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

        if (!HelperUtil.isBlank(filters.get("doctor_id"))) {
            sql.append(" AND doctor_id = ?");
            params.add(filters.get("doctor_id"));
        }
        if (!HelperUtil.isBlank(filters.get("patient_id"))) {
            sql.append(" AND patient_id = ?");
            params.add(filters.get("patient_id"));
        }
        if (!HelperUtil.isBlank(filters.get("department_id"))) {
            sql.append(" AND department_id = ?");
            params.add(filters.get("department_id"));
        }
        if (!HelperUtil.isBlank(filters.get("date"))) {
            sql.append(" AND appointment_date = ?");
            params.add(filters.get("date"));
        }
        if (!HelperUtil.isBlank(filters.get("status"))) {
            sql.append(" AND status = ?");
            params.add(filters.get("status"));
        }

        sql.append(" ORDER BY appointment_date DESC, time_slot ASC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM appointments WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Appointment with ID '" + id + "' not found");
        return list.get(0);
    }

    public Map<String, Object> create(Map<String, Object> data, AuthUser user) {
        String patientInput = HelperUtil.str(data, "patient_id", "").trim();
        String doctorInput = HelperUtil.str(data, "doctor_id", "").trim();
        String appointmentDate = HelperUtil.str(data, "appointment_date", "").trim();
        String timeSlot = HelperUtil.str(data, "time_slot", "").trim();

        if (HelperUtil.isBlank(patientInput) || HelperUtil.isBlank(doctorInput) || HelperUtil.isBlank(appointmentDate) || HelperUtil.isBlank(timeSlot)) {
            throw new ApiException("Patient, doctor, appointment date, and time slot are required");
        }

        if (appointmentDate.contains("/")) {
            String[] parts = appointmentDate.split("/");
            if (parts.length == 3 && parts[2].length() == 4) {
                appointmentDate = parts[2] + "-" + (parts[1].length() == 1 ? "0" + parts[1] : parts[1]) + "-" + (parts[0].length() == 1 ? "0" + parts[0] : parts[0]);
            }
        }

        Map<String, Object> patient = resolvePatient(patientInput);
        if (patient == null) throw new ApiException(404, "Patient '" + patientInput + "' not found");

        Map<String, Object> doctor = resolveDoctor(doctorInput);
        if (doctor == null) throw new ApiException(404, "Doctor '" + doctorInput + "' not found");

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
        String notes = HelperUtil.str(data, "notes", "");
        String now = HelperUtil.nowUtc();

        jdbc.update("""
                INSERT INTO appointments (
                  id, patient_id, patient_name, doctor_id, doctor_name,
                  department_id, department_name, appointment_date, time_slot,
                  reason, type, status, notes, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'scheduled', ?, ?, ?)
                """,
                aptId, patient.get("id"), patient.get("name"), docId, doctor.get("name"),
                doctor.get("department_id"), doctor.get("department_name"),
                appointmentDate, timeSlot, reason, type, notes, now, now
        );

        audit.log(user, "APPOINTMENT_BOOKED", "appointments",
                "Appointment booked for " + patient.get("name") + " with " + doctor.get("name") + " on " + appointmentDate + " (" + timeSlot + ")");

        return getById(aptId);
    }

    public Map<String, Object> updateStatus(String id, String status, Map<String, Object> extras, AuthUser user) {
        if (!VALID_STATUSES.contains(status)) {
            throw new ApiException("Invalid status: " + status + ". Must be one of: " + String.join(", ", VALID_STATUSES));
        }
        Map<String, Object> apt = getById(id);
        String notes = HelperUtil.str(extras, "notes", "");
        String rxNotes = HelperUtil.str(extras, "prescription_notes", "");

        jdbc.update("""
                UPDATE appointments SET
                  status = ?,
                  notes = CASE WHEN ? != '' THEN ? ELSE notes END,
                  prescription_notes = CASE WHEN ? != '' THEN ? ELSE prescription_notes END,
                  updated_at = ?
                WHERE id = ?
                """, status, notes, notes, rxNotes, rxNotes, HelperUtil.nowUtc(), id);

        audit.log(user, "APPOINTMENT_STATUS_CHANGED", "appointments", "Appointment " + id + " status updated to " + status);

        if ("completed".equals(status)) {
            billingService.createAppointmentCompletionInvoice(
                    id,
                    String.valueOf(apt.get("patient_id")),
                    String.valueOf(apt.get("patient_name")),
                    String.valueOf(apt.get("doctor_id")),
                    String.valueOf(apt.get("doctor_name"))
            );
        }
        return getById(id);
    }

    public Map<String, Object> reschedule(String id, Map<String, Object> data, AuthUser user) {
        Map<String, Object> apt = getById(id);
        String newDate = HelperUtil.str(data, "appointment_date", "");
        String newSlot = HelperUtil.str(data, "time_slot", "");
        if (HelperUtil.isBlank(newDate) || HelperUtil.isBlank(newSlot)) {
            throw new ApiException("New date and time slot are required for rescheduling");
        }

        List<Map<String, Object>> conflict = jdbc.queryForList("""
                SELECT id FROM appointments
                WHERE doctor_id = ? AND appointment_date = ? AND time_slot = ? AND id != ? AND status NOT IN ('cancelled', 'no_show')
                """, apt.get("doctor_id"), newDate, newSlot, id);
        if (!conflict.isEmpty()) {
            throw new ApiException("Doctor already has a booking for " + newSlot + " on " + newDate);
        }

        jdbc.update("UPDATE appointments SET appointment_date = ?, time_slot = ?, status = 'scheduled', updated_at = ? WHERE id = ?",
                newDate, newSlot, HelperUtil.nowUtc(), id);

        audit.log(user, "APPOINTMENT_RESCHEDULED", "appointments", "Appointment " + id + " rescheduled to " + newDate + " at " + newSlot);
        return getById(id);
    }

    public Map<String, Object> cancel(String id, String reason, AuthUser user) {
        String note = !HelperUtil.isBlank(reason) ? "Cancellation reason: " + reason : "";
        return updateStatus(id, "cancelled", Map.of("notes", note), user);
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
        return list.isEmpty() ? null : list.get(0);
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
        return list.isEmpty() ? null : list.get(0);
    }
}
