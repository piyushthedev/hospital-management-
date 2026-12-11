package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class LabService {

    private static final Set<String> VALID_STATUSES = Set.of("ordered", "sample_collected", "in_analysis", "completed", "cancelled");

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public LabService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public List<Map<String, Object>> getAllTests() {
        return jdbc.queryForList("SELECT * FROM lab_tests ORDER BY category ASC, name ASC");
    }

    public Map<String, Object> getTestById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM lab_tests WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Lab test '" + id + "' not found");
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
                HelperUtil.str(data, "normal_range", ""),
                HelperUtil.str(data, "sample_type", "Blood"),
                HelperUtil.nowUtc()
        );

        audit.log(user, "LAB_TEST_CATALOG_CREATED", "lab", "Lab test '" + name + "' (" + code + ") added to diagnostic catalog");
        return getTestById(id);
    }

    public List<Map<String, Object>> getAllOrders(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM lab_orders WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (!HelperUtil.isBlank(filters.get("patient_id"))) {
            sql.append(" AND patient_id = ?");
            params.add(filters.get("patient_id"));
        }
        if (!HelperUtil.isBlank(filters.get("doctor_id"))) {
            sql.append(" AND doctor_id = ?");
            params.add(filters.get("doctor_id"));
        }
        if (!HelperUtil.isBlank(filters.get("status"))) {
            sql.append(" AND status = ?");
            params.add(filters.get("status"));
        }
        if (!HelperUtil.isBlank(filters.get("search"))) {
            sql.append(" AND (LOWER(patient_name) LIKE LOWER(?) OR LOWER(test_name) LIKE LOWER(?) OR LOWER(id) LIKE LOWER(?))");
            String term = "%" + filters.get("search") + "%";
            params.add(term); params.add(term); params.add(term);
        }

        sql.append(" ORDER BY ordered_at DESC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getOrderById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM lab_orders WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Lab order '" + id + "' not found");
        return list.get(0);
    }

    public Map<String, Object> createOrder(Map<String, Object> data, AuthUser user) {
        String patientId = HelperUtil.strOrNull(data, "patient_id");
        String testId = HelperUtil.strOrNull(data, "test_id");
        if (HelperUtil.isBlank(patientId) || HelperUtil.isBlank(testId)) {
            throw new ApiException("Patient ID and Test ID are required");
        }

        List<Map<String, Object>> pats = jdbc.queryForList("SELECT id, name FROM patients WHERE id = ?", patientId);
        if (pats.isEmpty()) throw new ApiException(404, "Patient '" + patientId + "' not found");
        Map<String, Object> patient = pats.get(0);

        List<Map<String, Object>> tests = jdbc.queryForList("SELECT id, name, normal_range, price FROM lab_tests WHERE id = ?", testId);
        if (tests.isEmpty()) throw new ApiException(404, "Diagnostic test '" + testId + "' not found");
        Map<String, Object> test = tests.get(0);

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

        String orderId = HelperUtil.generateId("LBO");
        jdbc.update("""
                INSERT INTO lab_orders (id, patient_id, patient_name, doctor_id, doctor_name, test_id, test_name, status, normal_range, notes, ordered_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'ordered', ?, ?, ?)
                """, orderId, patient.get("id"), patient.get("name"), doctorId, doctorName, test.get("id"), test.get("name"),
                test.get("normal_range"), HelperUtil.str(data, "notes", ""), HelperUtil.nowUtc());

        audit.log(user, "LAB_ORDER_PLACED", "lab", "Diagnostic test " + test.get("name") + " ordered for " + patient.get("name"));
        return getOrderById(orderId);
    }

    public Map<String, Object> updateOrderStatus(String id, String status, Map<String, Object> data, AuthUser user) {
        if (!VALID_STATUSES.contains(status)) {
            throw new ApiException("Invalid status: " + status + ". Must be one of: " + String.join(", ", VALID_STATUSES));
        }
        Map<String, Object> order = getOrderById(id);
        String now = HelperUtil.nowUtc();

        String completedAt = "completed".equals(status) ? now : HelperUtil.strOrNull(order, "completed_at");
        String resultVal = HelperUtil.str(data, "result_value", "");
        String finalResult = !resultVal.isEmpty() ? resultVal : HelperUtil.strOrNull(order, "result_value");
        String notesVal = HelperUtil.str(data, "notes", "");
        String finalNotes = !notesVal.isEmpty() ? notesVal : HelperUtil.strOrNull(order, "notes");

        jdbc.update("UPDATE lab_orders SET status = ?, result_value = ?, notes = ?, completed_at = ? WHERE id = ?",
                status, finalResult, finalNotes, completedAt, id);

        audit.log(user, "LAB_ORDER_STATUS_CHANGED", "lab", "Lab order " + id + " status updated to " + status);

        if ("completed".equals(status) && !HelperUtil.isBlank(finalResult)) {
            jdbc.update("""
                    INSERT INTO medical_records (id, patient_id, doctor_id, doctor_name, record_type, diagnosis, notes, created_at)
                    VALUES (?, ?, ?, ?, 'lab_result', ?, ?, ?)
                    """,
                    HelperUtil.generateId("REC"),
                    order.get("patient_id"),
                    order.get("doctor_id"),
                    order.get("doctor_name"),
                    "Diagnostic Lab Report: " + order.get("test_name"),
                    "Result: " + finalResult + " (Reference: " + HelperUtil.str(order, "normal_range", "Standard") + "). " + (finalNotes != null ? finalNotes : ""),
                    now
            );
        }

        return getOrderById(id);
    }

    public Map<String, Object> deleteOrder(String id, AuthUser user) {
        Map<String, Object> order = getOrderById(id);
        if ("completed".equals(order.get("status"))) {
            throw new ApiException("Cannot delete completed diagnostic test results");
        }
        jdbc.update("DELETE FROM lab_orders WHERE id = ?", id);
        audit.log(user, "LAB_ORDER_DELETED", "lab", "Lab order " + id + " deleted");
        return Map.of("success", true, "message", "Lab order " + id + " removed");
    }
}
