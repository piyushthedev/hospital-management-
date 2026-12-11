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

@Service
public class PatientService {

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final BillingService billingService;

    public PatientService(JdbcTemplate jdbc, AuditService audit, BillingService billingService) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.billingService = billingService;
    }

    public List<Map<String, Object>> getAll(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("""
                SELECT p.*, b.room_number, b.bed_number, b.ward_type
                FROM patients p
                LEFT JOIN beds b ON p.bed_id = b.id
                WHERE 1=1
                """);
        List<Object> params = new ArrayList<>();

        if (!HelperUtil.isBlank(filters.get("status"))) {
            sql.append(" AND p.status = ?");
            params.add(filters.get("status"));
        }
        if (!HelperUtil.isBlank(filters.get("blood_group"))) {
            sql.append(" AND p.blood_group = ?");
            params.add(filters.get("blood_group"));
        }
        if (!HelperUtil.isBlank(filters.get("search"))) {
            sql.append(" AND (LOWER(p.name) LIKE LOWER(?) OR LOWER(p.id) LIKE LOWER(?) OR LOWER(p.phone) LIKE LOWER(?) OR LOWER(COALESCE(p.email,'')) LIKE LOWER(?))");
            String term = "%" + filters.get("search") + "%";
            params.add(term); params.add(term); params.add(term); params.add(term);
        }

        sql.append(" ORDER BY p.created_at DESC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("""
                SELECT p.*, b.room_number, b.bed_number, b.ward_type, b.daily_rate
                FROM patients p
                LEFT JOIN beds b ON p.bed_id = b.id
                WHERE p.id = ?
                """, id);
        if (list.isEmpty()) throw new ApiException(404, "Patient with ID '" + id + "' not found");

        Map<String, Object> patient = new LinkedHashMap<>(list.get(0));
        patient.put("medical_records", jdbc.queryForList("SELECT * FROM medical_records WHERE patient_id = ? ORDER BY created_at DESC", id));
        patient.put("admissions", jdbc.queryForList("""
                SELECT a.*, b.room_number, b.bed_number, b.ward_type
                FROM patient_admissions a
                LEFT JOIN beds b ON a.bed_id = b.id
                WHERE a.patient_id = ?
                ORDER BY a.admission_date DESC
                """, id));
        patient.put("appointments", jdbc.queryForList("SELECT * FROM appointments WHERE patient_id = ? ORDER BY appointment_date DESC, time_slot DESC", id));
        patient.put("invoices", jdbc.queryForList("SELECT * FROM invoices WHERE patient_id = ? ORDER BY issue_date DESC", id));
        return patient;
    }

    public Map<String, Object> create(Map<String, Object> data, AuthUser user) {
        String firstName = HelperUtil.str(data, "first_name", "").trim();
        String lastName = HelperUtil.str(data, "last_name", "").trim();
        String dob = HelperUtil.str(data, "date_of_birth", "").trim();
        String gender = HelperUtil.str(data, "gender", "").trim();
        String phone = HelperUtil.str(data, "phone", "").trim();

        if (HelperUtil.isBlank(firstName) || HelperUtil.isBlank(lastName) || HelperUtil.isBlank(dob) || HelperUtil.isBlank(gender) || HelperUtil.isBlank(phone)) {
            throw new ApiException("First name, last name, date of birth, gender, and phone number are required");
        }

        String fullName = firstName + " " + lastName;
        String patientId = HelperUtil.generateId("PAT");
        String email = HelperUtil.str(data, "email", "").trim();
        boolean createPortal = Boolean.TRUE.equals(data.get("create_portal_account"));
        String initPass = HelperUtil.str(data, "initial_password", "Patient123!");
        String now = HelperUtil.nowUtc();

        String userId = null;
        if (!email.isEmpty()) {
            List<Map<String, Object>> existingUsers = jdbc.queryForList("SELECT id FROM users WHERE LOWER(email) = LOWER(?)", email);
            if (!existingUsers.isEmpty()) {
                userId = String.valueOf(existingUsers.get(0).get("id"));
            } else if (createPortal) {
                userId = HelperUtil.generateId("USR");
                jdbc.update("""
                        INSERT INTO users (id, email, password_hash, name, role, phone, is_active, created_at, updated_at)
                        VALUES (?, ?, ?, ?, 'patient', ?, 1, ?, ?)
                        """, userId, email, ScryptUtil.hashPassword(initPass), fullName, phone, now, now);
            }
        }

        jdbc.update("""
                INSERT INTO patients (
                  id, user_id, first_name, last_name, name, date_of_birth, gender,
                  blood_group, phone, email, address, emergency_contact_name,
                  emergency_contact_phone, insurance_provider, insurance_policy_number,
                  status, allergies, chronic_conditions, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'outpatient', ?, ?, ?)
                """,
                patientId, userId, firstName, lastName, fullName, dob, gender,
                HelperUtil.str(data, "blood_group", ""),
                phone, email,
                HelperUtil.str(data, "address", ""),
                HelperUtil.str(data, "emergency_contact_name", ""),
                HelperUtil.str(data, "emergency_contact_phone", ""),
                HelperUtil.str(data, "insurance_provider", ""),
                HelperUtil.str(data, "insurance_policy_number", ""),
                HelperUtil.str(data, "allergies", ""),
                HelperUtil.str(data, "chronic_conditions", ""),
                now
        );

        audit.log(user, "PATIENT_REGISTERED", "patients", "Patient " + fullName + " (" + patientId + ") registered");
        billingService.createRegistrationInvoice(patientId);

        return getById(patientId);
    }

    public Map<String, Object> update(String id, Map<String, Object> data, AuthUser user) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM patients WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Patient with ID '" + id + "' not found");
        Map<String, Object> existing = list.get(0);

        String firstName = data.containsKey("first_name") && data.get("first_name") != null ? String.valueOf(data.get("first_name")).trim() : HelperUtil.str(existing, "first_name", "");
        String lastName = data.containsKey("last_name") && data.get("last_name") != null ? String.valueOf(data.get("last_name")).trim() : HelperUtil.str(existing, "last_name", "");
        String name = firstName + " " + lastName;

        jdbc.update("""
                UPDATE patients SET
                  first_name = ?, last_name = ?, name = ?, date_of_birth = ?, gender = ?,
                  blood_group = ?, phone = ?, email = ?, address = ?, emergency_contact_name = ?,
                  emergency_contact_phone = ?, insurance_provider = ?, insurance_policy_number = ?,
                  allergies = ?, chronic_conditions = ?
                WHERE id = ?
                """,
                firstName, lastName, name,
                data.containsKey("date_of_birth") ? data.get("date_of_birth") : existing.get("date_of_birth"),
                data.containsKey("gender") ? data.get("gender") : existing.get("gender"),
                data.containsKey("blood_group") ? data.get("blood_group") : existing.get("blood_group"),
                data.containsKey("phone") ? data.get("phone") : existing.get("phone"),
                data.containsKey("email") ? data.get("email") : existing.get("email"),
                data.containsKey("address") ? data.get("address") : existing.get("address"),
                data.containsKey("emergency_contact_name") ? data.get("emergency_contact_name") : existing.get("emergency_contact_name"),
                data.containsKey("emergency_contact_phone") ? data.get("emergency_contact_phone") : existing.get("emergency_contact_phone"),
                data.containsKey("insurance_provider") ? data.get("insurance_provider") : existing.get("insurance_provider"),
                data.containsKey("insurance_policy_number") ? data.get("insurance_policy_number") : existing.get("insurance_policy_number"),
                data.containsKey("allergies") ? data.get("allergies") : existing.get("allergies"),
                data.containsKey("chronic_conditions") ? data.get("chronic_conditions") : existing.get("chronic_conditions"),
                id
        );

        audit.log(user, "PATIENT_UPDATED", "patients", "Patient details updated for " + name + " (" + id + ")");
        return getById(id);
    }

    public Map<String, Object> admit(String patientId, Map<String, Object> data, AuthUser user) {
        List<Map<String, Object>> pats = jdbc.queryForList("SELECT * FROM patients WHERE id = ?", patientId);
        if (pats.isEmpty()) throw new ApiException(404, "Patient '" + patientId + "' not found");
        Map<String, Object> patient = pats.get(0);

        if ("admitted".equals(patient.get("status"))) {
            throw new ApiException("Patient '" + patient.get("name") + "' is already admitted to bed " + patient.get("bed_id"));
        }

        String bedId = HelperUtil.strOrNull(data, "bed_id");
        List<Map<String, Object>> beds = jdbc.queryForList("SELECT * FROM beds WHERE id = ?", bedId);
        if (beds.isEmpty()) throw new ApiException(404, "Bed '" + bedId + "' not found");
        Map<String, Object> bed = beds.get(0);

        if (!"available".equals(bed.get("status"))) {
            throw new ApiException("Bed '" + bed.get("room_number") + "-" + bed.get("bed_number") + "' is not available (Current status: " + bed.get("status") + ")");
        }

        String admissionId = HelperUtil.generateId("ADM");
        String now = HelperUtil.nowUtc();

        jdbc.update("UPDATE beds SET status = 'occupied', current_patient_id = ?, current_patient_name = ?, admitted_at = ? WHERE id = ?",
                patientId, patient.get("name"), now, bedId);
        jdbc.update("UPDATE patients SET status = 'admitted', bed_id = ? WHERE id = ?", bedId, patientId);
        jdbc.update("""
                INSERT INTO patient_admissions (id, patient_id, bed_id, admission_date, reason, doctor_id, status, notes, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'admitted', ?, ?)
                """, admissionId, patientId, bedId, now, HelperUtil.str(data, "reason", ""), HelperUtil.strOrNull(data, "doctor_id"), HelperUtil.str(data, "notes", ""), now);

        audit.log(user, "PATIENT_ADMITTED", "patients", "Patient " + patient.get("name") + " admitted to " + bed.get("room_number") + " (" + bed.get("bed_number") + ")");
        return getById(patientId);
    }

    public Map<String, Object> discharge(String patientId, Map<String, Object> data, AuthUser user) {
        List<Map<String, Object>> pats = jdbc.queryForList("SELECT * FROM patients WHERE id = ?", patientId);
        if (pats.isEmpty()) throw new ApiException(404, "Patient '" + patientId + "' not found");
        Map<String, Object> patient = pats.get(0);

        if (!"admitted".equals(patient.get("status"))) {
            throw new ApiException("Patient '" + patient.get("name") + "' is not currently admitted");
        }

        String bedId = HelperUtil.strOrNull(patient, "bed_id");
        String now = HelperUtil.nowUtc();
        String notes = HelperUtil.str(data, "notes", "");

        if (!HelperUtil.isBlank(bedId)) {
            jdbc.update("UPDATE beds SET status = 'available', current_patient_id = NULL, current_patient_name = NULL, admitted_at = NULL WHERE id = ?", bedId);
        }

        jdbc.update("""
                UPDATE patient_admissions
                SET discharge_date = ?, status = 'discharged', notes = COALESCE(notes || ' ', '') || ?
                WHERE patient_id = ? AND status = 'admitted'
                """, now, !notes.isEmpty() ? "Discharge notes: " + notes : "", patientId);

        jdbc.update("UPDATE patients SET status = 'discharged', bed_id = NULL WHERE id = ?", patientId);
        audit.log(user, "PATIENT_DISCHARGED", "patients", "Patient " + patient.get("name") + " discharged from hospital");
        return getById(patientId);
    }

    public Map<String, Object> addMedicalRecord(String patientId, Map<String, Object> data, AuthUser user) {
        List<Map<String, Object>> pats = jdbc.queryForList("SELECT name FROM patients WHERE id = ?", patientId);
        if (pats.isEmpty()) throw new ApiException(404, "Patient '" + patientId + "' not found");
        Map<String, Object> patient = pats.get(0);

        String doctorId = HelperUtil.strOrNull(data, "doctor_id");
        String doctorName = null;

        if (user != null && "doctor".equals(user.role())) {
            List<Map<String, Object>> docs = jdbc.queryForList("SELECT id, name FROM doctors WHERE user_id = ?", user.id());
            if (!docs.isEmpty()) {
                doctorId = String.valueOf(docs.get(0).get("id"));
                doctorName = String.valueOf(docs.get(0).get("name"));
            }
        }
        if (doctorName == null && !HelperUtil.isBlank(doctorId)) {
            List<Map<String, Object>> docs = jdbc.queryForList("SELECT name FROM doctors WHERE id = ?", doctorId);
            if (!docs.isEmpty()) doctorName = String.valueOf(docs.get(0).get("name"));
        }

        String recordId = HelperUtil.generateId("REC");
        String recordType = HelperUtil.str(data, "record_type", "consultation");
        Object vitalsObj = data.get("vitals");
        String vitalsStr = null;
        if (vitalsObj instanceof Map<?, ?> map) {
            StringBuilder sb = new StringBuilder("{");
            int idx = 0;
            for (Map.Entry<?, ?> e : map.entrySet()) {
                if (idx++ > 0) sb.append(",");
                sb.append("\"").append(e.getKey()).append("\":\"").append(String.valueOf(e.getValue()).replace("\"", "\\\"")).append("\"");
            }
            sb.append("}");
            vitalsStr = sb.toString();
        } else if (vitalsObj != null) {
            vitalsStr = String.valueOf(vitalsObj);
        }

        jdbc.update("""
                INSERT INTO medical_records (id, patient_id, doctor_id, doctor_name, appointment_id, record_type, diagnosis, prescription, symptoms, vitals, notes, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                recordId, patientId, doctorId, doctorName,
                HelperUtil.strOrNull(data, "appointment_id"),
                recordType,
                HelperUtil.str(data, "diagnosis", ""),
                HelperUtil.str(data, "prescription", ""),
                HelperUtil.str(data, "symptoms", ""),
                vitalsStr,
                HelperUtil.str(data, "notes", ""),
                HelperUtil.nowUtc()
        );

        audit.log(user, "MEDICAL_RECORD_ADDED", "patients", "Medical record (" + recordType + ") added for " + patient.get("name"));
        return jdbc.queryForMap("SELECT * FROM medical_records WHERE id = ?", recordId);
    }

    public Map<String, Object> delete(String id, AuthUser user) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM patients WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Patient '" + id + "' not found");
        Map<String, Object> patient = list.get(0);

        if ("admitted".equals(patient.get("status"))) {
            throw new ApiException("Cannot delete patient '" + patient.get("name") + "' while actively admitted. Discharge first.");
        }

        jdbc.update("DELETE FROM medical_records WHERE patient_id = ?", id);
        jdbc.update("DELETE FROM patient_admissions WHERE patient_id = ?", id);
        jdbc.update("DELETE FROM patients WHERE id = ?", id);

        audit.log(user, "PATIENT_DELETED", "patients", "Patient " + patient.get("name") + " (" + id + ") deleted");
        return Map.of("success", true, "message", "Patient " + patient.get("name") + " deleted successfully");
    }
}
