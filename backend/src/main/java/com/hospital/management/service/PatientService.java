package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class PatientService {

    private static final String KEY_STATUS = "status";
    private static final String KEY_BLOOD_GROUP = "blood_group";
    private static final String KEY_FIRST_NAME = "first_name";
    private static final String KEY_LAST_NAME = "last_name";
    private static final String KEY_DOB = "date_of_birth";
    private static final String KEY_GENDER = "gender";
    private static final String KEY_PHONE = "phone";
    private static final String KEY_EMAIL = "email";
    private static final String KEY_ADDRESS = "address";
    private static final String KEY_EC_NAME = "emergency_contact_name";
    private static final String KEY_EC_PHONE = "emergency_contact_phone";
    private static final String KEY_INS_PROV = "insurance_provider";
    private static final String KEY_INS_POL = "insurance_policy_number";
    private static final String KEY_ALLERGIES = "allergies";
    private static final String KEY_CHRONIC = "chronic_conditions";
    private static final String KEY_BED_ID = "bed_id";
    private static final String KEY_NOTES = "notes";
    private static final String MODULE_PATIENTS = "patients";
    private static final String STATUS_ADMITTED = "admitted";
    private static final String PATIENT_PREFIX = "Patient ";
    private static final String PATIENT_QUOTED_PREFIX = "Patient '";
    private static final String NOT_FOUND_SUFFIX = "' not found";
    private static final String SQL_PATIENT_BY_ID = "SELECT * FROM patients WHERE id = ?";

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final BillingService billingService;
    private final EntityLookupService lookup;
    private final ObjectMapper objectMapper;

    public PatientService(JdbcTemplate jdbc, AuditService audit, BillingService billingService, EntityLookupService lookup, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.billingService = billingService;
        this.lookup = lookup;
        this.objectMapper = objectMapper;
    }

    public List<Map<String, Object>> getAll(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("""
                SELECT p.*, b.room_number, b.bed_number, b.ward_type
                FROM patients p
                LEFT JOIN beds b ON p.bed_id = b.id
                WHERE 1=1
                """);
        List<Object> params = new ArrayList<>();

        HelperUtil.addEq(sql, params, "p.status", filters.get(KEY_STATUS));
        HelperUtil.addEq(sql, params, "p.blood_group", filters.get(KEY_BLOOD_GROUP));
        HelperUtil.addSearch(sql, params, filters.get("search"), "p.name", "p.id", "p.phone", "p.email");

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
        if (list.isEmpty()) throw new ApiException(404, "Patient with ID '" + id + NOT_FOUND_SUFFIX);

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
        patient.put("lab_orders", jdbc.queryForList("SELECT * FROM lab_orders WHERE patient_id = ? ORDER BY ordered_at DESC", id));
        return patient;
    }

    public Map<String, Object> getByUser(AuthUser user) {
        if (user == null) {
            throw new ApiException(401, "Unauthorized");
        }
        List<Map<String, Object>> pats = jdbc.queryForList(
                "SELECT id FROM patients WHERE user_id = ? OR LOWER(email) = LOWER(?) LIMIT 1",
                user.id(), user.email() != null ? user.email() : ""
        );
        if (pats.isEmpty()) {
            throw new ApiException(404, "No patient profile is linked to this account yet");
        }
        return getById(String.valueOf(pats.get(0).get("id")));
    }

    public Map<String, Object> create(Map<String, Object> data, AuthUser user) {
        String firstName = HelperUtil.str(data, KEY_FIRST_NAME, "").trim();
        String lastName = HelperUtil.str(data, KEY_LAST_NAME, "").trim();
        String dob = HelperUtil.str(data, KEY_DOB, "").trim();
        String gender = HelperUtil.str(data, KEY_GENDER, "").trim();
        String phone = HelperUtil.str(data, KEY_PHONE, "").trim();

        if (HelperUtil.isBlank(firstName) || HelperUtil.isBlank(lastName) || HelperUtil.isBlank(dob) || HelperUtil.isBlank(gender) || HelperUtil.isBlank(phone)) {
            throw new ApiException("First name, last name, date of birth, gender, and phone number are required");
        }

        String fullName = firstName + " " + lastName;
        String patientId = HelperUtil.generateId("PAT");
        String email = HelperUtil.str(data, KEY_EMAIL, "").trim();
        String now = HelperUtil.nowUtc();
        String userId = lookup.resolveOrCreateUser(
                email, fullName, phone, "patient",
                Boolean.TRUE.equals(data.get("create_portal_account")),
                HelperUtil.str(data, "initial_password", "Patient123!"),
                now
        );

        jdbc.update("""
                INSERT INTO patients (
                  id, user_id, first_name, last_name, name, date_of_birth, gender,
                  blood_group, phone, email, address, emergency_contact_name,
                  emergency_contact_phone, insurance_provider, insurance_policy_number,
                  status, allergies, chronic_conditions, created_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'outpatient', ?, ?, ?)
                """,
                patientId, userId, firstName, lastName, fullName, dob, gender,
                HelperUtil.str(data, KEY_BLOOD_GROUP, ""),
                phone, email,
                HelperUtil.str(data, KEY_ADDRESS, ""),
                HelperUtil.str(data, KEY_EC_NAME, ""),
                HelperUtil.str(data, KEY_EC_PHONE, ""),
                HelperUtil.str(data, KEY_INS_PROV, ""),
                HelperUtil.str(data, KEY_INS_POL, ""),
                HelperUtil.str(data, KEY_ALLERGIES, ""),
                HelperUtil.str(data, KEY_CHRONIC, ""),
                now
        );

        audit.log(user, "PATIENT_REGISTERED", MODULE_PATIENTS, PATIENT_PREFIX + fullName + " (" + patientId + ") registered");
        billingService.createRegistrationInvoice(patientId);

        return getById(patientId);
    }

    public Map<String, Object> update(String id, Map<String, Object> data, AuthUser user) {
        Map<String, Object> existing = requirePatient(id);
        String firstName = nonNullTrimmed(data, existing, KEY_FIRST_NAME);
        String lastName = nonNullTrimmed(data, existing, KEY_LAST_NAME);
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
                HelperUtil.valOr(data, existing, KEY_DOB),
                HelperUtil.valOr(data, existing, KEY_GENDER),
                HelperUtil.valOr(data, existing, KEY_BLOOD_GROUP),
                HelperUtil.valOr(data, existing, KEY_PHONE),
                HelperUtil.valOr(data, existing, KEY_EMAIL),
                HelperUtil.valOr(data, existing, KEY_ADDRESS),
                HelperUtil.valOr(data, existing, KEY_EC_NAME),
                HelperUtil.valOr(data, existing, KEY_EC_PHONE),
                HelperUtil.valOr(data, existing, KEY_INS_PROV),
                HelperUtil.valOr(data, existing, KEY_INS_POL),
                HelperUtil.valOr(data, existing, KEY_ALLERGIES),
                HelperUtil.valOr(data, existing, KEY_CHRONIC),
                id
        );

        audit.log(user, "PATIENT_UPDATED", MODULE_PATIENTS, "Patient details updated for " + name + " (" + id + ")");
        return getById(id);
    }

    @Transactional
    public Map<String, Object> admit(String patientId, Map<String, Object> data, AuthUser user) {
        Map<String, Object> patient = requirePatient(patientId);
        if (STATUS_ADMITTED.equals(patient.get(KEY_STATUS))) {
            throw new ApiException(PATIENT_QUOTED_PREFIX + patient.get("name") + "' is already admitted to bed " + patient.get(KEY_BED_ID));
        }

        String bedId = HelperUtil.strOrNull(data, KEY_BED_ID);
        List<Map<String, Object>> beds = jdbc.queryForList("SELECT * FROM beds WHERE id = ?", bedId);
        if (beds.isEmpty()) throw new ApiException(404, "Bed '" + bedId + NOT_FOUND_SUFFIX);
        Map<String, Object> bed = beds.get(0);

        String admissionId = HelperUtil.generateId("ADM");
        String now = HelperUtil.nowUtc();

        int claimed = jdbc.update(
                "UPDATE beds SET status = 'occupied', current_patient_id = ?, current_patient_name = ?, admitted_at = ? WHERE id = ? AND status = 'available'",
                patientId, patient.get("name"), now, bedId
        );
        if (claimed != 1) {
            throw new ApiException(409, "Bed '" + bed.get("room_number") + "-" + bed.get("bed_number") + "' is not available (Current status: " + bed.get(KEY_STATUS) + ")");
        }
        int patUpdated = jdbc.update(
                "UPDATE patients SET status = 'admitted', bed_id = ? WHERE id = ? AND status <> 'admitted'",
                bedId, patientId
        );
        if (patUpdated != 1) {
            throw new ApiException(409, PATIENT_QUOTED_PREFIX + patient.get("name") + "' was already admitted concurrently");
        }
        jdbc.update("""
                INSERT INTO patient_admissions (id, patient_id, bed_id, admission_date, reason, doctor_id, status, notes, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 'admitted', ?, ?)
                """, admissionId, patientId, bedId, now, HelperUtil.str(data, "reason", ""), HelperUtil.strOrNull(data, "doctor_id"), HelperUtil.str(data, KEY_NOTES, ""), now);

        audit.log(user, "PATIENT_ADMITTED", MODULE_PATIENTS, PATIENT_PREFIX + patient.get("name") + " admitted to " + bed.get("room_number") + " (" + bed.get("bed_number") + ")");
        return getById(patientId);
    }

    @Transactional
    public Map<String, Object> discharge(String patientId, Map<String, Object> data, AuthUser user) {
        Map<String, Object> patient = requirePatient(patientId);
        if (!STATUS_ADMITTED.equals(patient.get(KEY_STATUS))) {
            throw new ApiException(PATIENT_QUOTED_PREFIX + patient.get("name") + "' is not currently admitted");
        }

        String bedId = HelperUtil.strOrNull(patient, KEY_BED_ID);
        String now = HelperUtil.nowUtc();
        String notes = HelperUtil.str(data, KEY_NOTES, "");

        if (!HelperUtil.isBlank(bedId)) {
            jdbc.update("UPDATE beds SET status = 'available', current_patient_id = NULL, current_patient_name = NULL, admitted_at = NULL WHERE id = ?", bedId);
        }

        jdbc.update("""
                UPDATE patient_admissions
                SET discharge_date = ?, status = 'discharged', notes = COALESCE(notes || ' ', '') || ?
                WHERE patient_id = ? AND status = 'admitted'
                """, now, !notes.isEmpty() ? "Discharge notes: " + notes : "", patientId);

        jdbc.update("UPDATE patients SET status = 'discharged', bed_id = NULL WHERE id = ?", patientId);
        audit.log(user, "PATIENT_DISCHARGED", MODULE_PATIENTS, PATIENT_PREFIX + patient.get("name") + " discharged from hospital");
        return getById(patientId);
    }

    public Map<String, Object> addMedicalRecord(String patientId, Map<String, Object> data, AuthUser user) {
        Map<String, Object> patient = requirePatient(patientId);
        String[] docInfo = lookup.resolveDoctor(user, HelperUtil.strOrNull(data, "doctor_id"), null);

        String recordId = HelperUtil.generateId("REC");
        String recordType = HelperUtil.str(data, "record_type", "consultation");
        String vitalsStr = serializeVitals(data.get("vitals"));

        jdbc.update("""
                INSERT INTO medical_records (id, patient_id, doctor_id, doctor_name, appointment_id, record_type, diagnosis, prescription, symptoms, vitals, notes, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                recordId, patientId, docInfo[0], docInfo[1],
                HelperUtil.strOrNull(data, "appointment_id"),
                recordType,
                HelperUtil.str(data, "diagnosis", ""),
                HelperUtil.str(data, "prescription", ""),
                HelperUtil.str(data, "symptoms", ""),
                vitalsStr,
                HelperUtil.str(data, KEY_NOTES, ""),
                HelperUtil.nowUtc()
        );

        audit.log(user, "MEDICAL_RECORD_ADDED", MODULE_PATIENTS, "Medical record (" + recordType + ") added for " + patient.get("name"));
        return jdbc.queryForMap("SELECT * FROM medical_records WHERE id = ?", recordId);
    }

    public Map<String, Object> delete(String id, AuthUser user) {
        Map<String, Object> patient = requirePatient(id);
        if (STATUS_ADMITTED.equals(patient.get(KEY_STATUS))) {
            throw new ApiException("Cannot delete patient '" + patient.get("name") + "' while actively admitted. Discharge first.");
        }

        jdbc.update("DELETE FROM medical_records WHERE patient_id = ?", id);
        jdbc.update("DELETE FROM patient_admissions WHERE patient_id = ?", id);
        jdbc.update("DELETE FROM patients WHERE id = ?", id);

        audit.log(user, "PATIENT_DELETED", MODULE_PATIENTS, PATIENT_PREFIX + patient.get("name") + " (" + id + ") deleted");
        return Map.of("success", true, "message", PATIENT_PREFIX + patient.get("name") + " deleted successfully");
    }

    private Map<String, Object> requirePatient(String id) {
        List<Map<String, Object>> list = jdbc.queryForList(SQL_PATIENT_BY_ID, id);
        if (list.isEmpty()) throw new ApiException(404, PATIENT_QUOTED_PREFIX + id + NOT_FOUND_SUFFIX);
        return list.get(0);
    }

    private static String nonNullTrimmed(Map<String, Object> data, Map<String, Object> existing, String key) {
        Object candidate = data.get(key);
        return data.containsKey(key) && candidate != null
                ? String.valueOf(candidate).trim()
                : HelperUtil.str(existing, key, "");
    }

    private String serializeVitals(Object vitalsObj) {
        if (vitalsObj == null) {
            return null;
        }
        if (!(vitalsObj instanceof Map<?, ?> map)) {
            return String.valueOf(vitalsObj);
        }
        try {
            return objectMapper.writeValueAsString(map);
        } catch (Exception ex) {
            throw new ApiException(400, "Invalid vitals format");
        }
    }
}
