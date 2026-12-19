package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class LabService {

    private static final String STATUS_COMPLETED = "completed";
    private static final Set<String> VALID_STATUSES = Set.of("ordered", "sample_collected", "in_analysis", STATUS_COMPLETED, "cancelled");
    private static final String COLLECTION_WALK_IN = "walk_in";
    private static final Set<String> VALID_COLLECTION_TYPES = Set.of(COLLECTION_WALK_IN, "home_collection");
    private static final String KEY_NORMAL_RANGE = "normal_range";
    private static final String KEY_PATIENT_ID = "patient_id";
    private static final String KEY_DOCTOR_ID = "doctor_id";
    private static final String KEY_STATUS = "status";
    private static final String KEY_NOTES = "notes";
    private static final String KEY_SCHEDULED_DATE = "scheduled_date";
    private static final String KEY_TIME_SLOT = "time_slot";
    private static final String KEY_COLLECTION_TYPE = "collection_type";
    private static final String LAB_ORDER_PREFIX = "Lab order ";
    private static final String NOT_FOUND_SUFFIX = "' not found";
    private static final String DATE_PATTERN = "\\d{4}-\\d{2}-\\d{2}";

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final EntityLookupService lookup;

    public LabService(JdbcTemplate jdbc, AuditService audit, EntityLookupService lookup) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.lookup = lookup;
    }

    public List<Map<String, Object>> getAllTests() {
        return jdbc.queryForList("SELECT * FROM lab_tests ORDER BY category ASC, name ASC");
    }

    public Map<String, Object> getTestById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM lab_tests WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Lab test '" + id + NOT_FOUND_SUFFIX);
        return list.get(0);
    }

    public Map<String, Object> createTest(Map<String, Object> data, AuthUser user) {
        String name = HelperUtil.str(data, "name", "").trim();
        String code = HelperUtil.str(data, "code", "").trim();
        if (HelperUtil.isBlank(name) || HelperUtil.isBlank(code)) {
            throw new ApiException("Lab test name and code are required");
        }

        List<Map<String, Object>> existing = jdbc.queryForList("SELECT id FROM lab_tests WHERE LOWER(code) = LOWER(?)", code);
        if (!existing.isEmpty()) throw new ApiException("Lab test with code '" + code + "' already exists");

        String id = HelperUtil.generateId("LAB");
        jdbc.update("""
                INSERT INTO lab_tests (id, name, code, category, price, normal_range, sample_type, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, name, code.toUpperCase(),
                HelperUtil.str(data, "category", "Biochemistry"),
                HelperUtil.toDouble(data.get("price"), 50.0),
                HelperUtil.str(data, KEY_NORMAL_RANGE, ""),
                HelperUtil.str(data, "sample_type", "Blood"),
                HelperUtil.nowUtc()
        );

        audit.log(user, "LAB_TEST_CATALOG_CREATED", "lab", "Lab test '" + name + "' (" + code + ") added to diagnostic catalog");
        return getTestById(id);
    }

    public List<Map<String, Object>> getAllOrders(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM lab_orders WHERE 1=1");
        List<Object> params = new ArrayList<>();

        HelperUtil.addEq(sql, params, KEY_PATIENT_ID, filters.get(KEY_PATIENT_ID));
        HelperUtil.addEq(sql, params, KEY_DOCTOR_ID, filters.get(KEY_DOCTOR_ID));
        HelperUtil.addEq(sql, params, KEY_STATUS, filters.get(KEY_STATUS));
        HelperUtil.addEq(sql, params, KEY_SCHEDULED_DATE, filters.get(KEY_SCHEDULED_DATE));
        HelperUtil.addSearch(sql, params, filters.get("search"), "patient_name", "test_name", "id");

        sql.append(" ORDER BY ordered_at DESC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getOrderById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM lab_orders WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Lab order '" + id + NOT_FOUND_SUFFIX);
        return list.get(0);
    }

    public Map<String, Object> createOrder(Map<String, Object> data, AuthUser user) {
        String patientId = HelperUtil.strOrNull(data, KEY_PATIENT_ID);
        String testId = HelperUtil.strOrNull(data, "test_id");
        if (HelperUtil.isBlank(patientId) || HelperUtil.isBlank(testId)) {
            throw new ApiException("Patient ID and Test ID are required");
        }

        List<Map<String, Object>> pats = jdbc.queryForList("SELECT id, name FROM patients WHERE id = ?", patientId);
        if (pats.isEmpty()) throw new ApiException(404, "Patient '" + patientId + NOT_FOUND_SUFFIX);
        Map<String, Object> patient = pats.get(0);

        List<Map<String, Object>> tests = jdbc.queryForList("SELECT id, name, normal_range, price FROM lab_tests WHERE id = ?", testId);
        if (tests.isEmpty()) throw new ApiException(404, "Diagnostic test '" + testId + NOT_FOUND_SUFFIX);
        Map<String, Object> test = tests.get(0);

        String scheduledDate = validateScheduledDate(HelperUtil.strOrNull(data, KEY_SCHEDULED_DATE));
        String timeSlot = HelperUtil.strOrNull(data, KEY_TIME_SLOT);
        String collectionType = resolveCollectionType(HelperUtil.strOrNull(data, KEY_COLLECTION_TYPE));
        boolean isPatientSelfBook = user != null && "patient".equals(user.role());
        String[] docInfo = resolveOrderingDoctor(user, data, isPatientSelfBook);

        String orderId = HelperUtil.generateId("LBO");
        jdbc.update("""
                INSERT INTO lab_orders (id, patient_id, patient_name, doctor_id, doctor_name, test_id, test_name, status, normal_range, notes, scheduled_date, time_slot, collection_type, ordered_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'ordered', ?, ?, ?, ?, ?, ?)
                """, orderId, patient.get("id"), patient.get("name"), docInfo[0], docInfo[1], test.get("id"), test.get("name"),
                test.get(KEY_NORMAL_RANGE), HelperUtil.str(data, KEY_NOTES, ""),
                scheduledDate, timeSlot, collectionType, HelperUtil.nowUtc());

        String slotSuffix = buildSlotAuditSuffix(scheduledDate, timeSlot);
        audit.log(user, "LAB_ORDER_PLACED", "lab", "Diagnostic test " + test.get("name") + " booked for " + patient.get("name") + slotSuffix);
        return getOrderById(orderId);
    }

    private String[] resolveOrderingDoctor(AuthUser user, Map<String, Object> data, boolean isPatientSelfBook) {
        String requestedDoctor = HelperUtil.strOrNull(data, KEY_DOCTOR_ID);
        if (isPatientSelfBook && HelperUtil.isBlank(requestedDoctor)) {
            return new String[]{null, "Self-Requested (Patient)"};
        }
        return lookup.resolveDoctor(user, requestedDoctor, null);
    }

    private String validateScheduledDate(String rawDate) {
        if (HelperUtil.isBlank(rawDate)) {
            return null;
        }
        String trimmed = rawDate.trim();
        if (!trimmed.matches(DATE_PATTERN)) {
            throw new ApiException("Invalid scheduled_date format. Use YYYY-MM-DD");
        }
        return trimmed;
    }

    private String resolveCollectionType(String rawType) {
        if (HelperUtil.isBlank(rawType)) {
            return COLLECTION_WALK_IN;
        }
        String normalized = rawType.trim().toLowerCase(Locale.ROOT);
        if (!VALID_COLLECTION_TYPES.contains(normalized)) {
            throw new ApiException("Invalid collection_type. Must be 'walk_in' or 'home_collection'");
        }
        return normalized;
    }

    private String buildSlotAuditSuffix(String scheduledDate, String timeSlot) {
        if (HelperUtil.isBlank(scheduledDate) && HelperUtil.isBlank(timeSlot)) {
            return "";
        }
        return " (slot: " + (scheduledDate != null ? scheduledDate : "unscheduled")
                + (timeSlot != null ? " " + timeSlot : "") + ")";
    }

    public Map<String, Object> updateOrderStatus(String id, String status, Map<String, Object> data, AuthUser user) {
        if (!VALID_STATUSES.contains(status)) {
            throw new ApiException("Invalid status: " + status + ". Must be one of: " + String.join(", ", VALID_STATUSES));
        }
        Map<String, Object> order = getOrderById(id);
        String now = HelperUtil.nowUtc();

        String completedAt = STATUS_COMPLETED.equals(status) ? now : HelperUtil.strOrNull(order, "completed_at");
        String resultVal = HelperUtil.str(data, "result_value", "");
        String finalResult = !resultVal.isEmpty() ? resultVal : HelperUtil.strOrNull(order, "result_value");
        String notesVal = HelperUtil.str(data, KEY_NOTES, "");
        String finalNotes = !notesVal.isEmpty() ? notesVal : HelperUtil.strOrNull(order, KEY_NOTES);

        jdbc.update("UPDATE lab_orders SET status = ?, result_value = ?, notes = ?, completed_at = ? WHERE id = ?",
                status, finalResult, finalNotes, completedAt, id);

        audit.log(user, "LAB_ORDER_STATUS_CHANGED", "lab", LAB_ORDER_PREFIX + id + " status updated to " + status);

        if (STATUS_COMPLETED.equals(status) && !HelperUtil.isBlank(finalResult)) {
            jdbc.update("""
                    INSERT INTO medical_records (id, patient_id, doctor_id, doctor_name, record_type, diagnosis, notes, created_at)
                    VALUES (?, ?, ?, ?, 'lab_result', ?, ?, ?)
                    """,
                    HelperUtil.generateId("REC"),
                    order.get(KEY_PATIENT_ID),
                    order.get(KEY_DOCTOR_ID),
                    order.get("doctor_name"),
                    "Diagnostic Lab Report: " + order.get("test_name"),
                    "Result: " + finalResult + " (Reference: " + HelperUtil.str(order, KEY_NORMAL_RANGE, "Standard") + "). " + (finalNotes != null ? finalNotes : ""),
                    now
            );
        }

        return getOrderById(id);
    }

    public Map<String, Object> deleteOrder(String id, AuthUser user) {
        Map<String, Object> order = getOrderById(id);
        if (STATUS_COMPLETED.equals(order.get(KEY_STATUS))) {
            throw new ApiException("Cannot delete completed diagnostic test results");
        }
        jdbc.update("DELETE FROM lab_orders WHERE id = ?", id);
        audit.log(user, "LAB_ORDER_DELETED", "lab", LAB_ORDER_PREFIX + id + " deleted");
        return Map.of("success", true, "message", LAB_ORDER_PREFIX + id + " removed");
    }
}
