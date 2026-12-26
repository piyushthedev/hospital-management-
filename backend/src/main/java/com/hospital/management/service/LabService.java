package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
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
    private static final long MAX_REPORT_BYTES = 5L * 1024 * 1024;
    private static final int MAX_REPORT_PAYLOAD_BYTES = 65_536;
    private static final String ORDER_SELECT_SQL = """
            SELECT o.*,
                   p.date_of_birth AS patient_dob,
                   p.gender AS patient_gender,
                   p.phone AS patient_phone,
                   p.email AS patient_email,
                   p.blood_group AS patient_blood_group,
                   p.address AS patient_address,
                   t.code AS test_code,
                   t.category AS test_category,
                   t.sample_type AS sample_type
            FROM lab_orders o
            LEFT JOIN patients p ON p.id = o.patient_id
            LEFT JOIN lab_tests t ON t.id = o.test_id
            """;
    private static final Map<String, String> ALLOWED_REPORT_TYPES = Map.of(
            ".pdf", "application/pdf",
            ".png", "image/png",
            ".jpg", "image/jpeg",
            ".jpeg", "image/jpeg",
            ".txt", "text/plain"
    );

    public record LabReportFile(String fileName, String contentType, byte[] data) {}

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final EntityLookupService lookup;
    private final ObjectMapper objectMapper;

    public LabService(JdbcTemplate jdbc, AuditService audit, EntityLookupService lookup, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.lookup = lookup;
        this.objectMapper = objectMapper;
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
        StringBuilder sql = new StringBuilder(ORDER_SELECT_SQL).append(" WHERE 1=1");
        List<Object> params = new ArrayList<>();

        HelperUtil.addEq(sql, params, "o." + KEY_PATIENT_ID, filters.get(KEY_PATIENT_ID));
        HelperUtil.addEq(sql, params, "o." + KEY_DOCTOR_ID, filters.get(KEY_DOCTOR_ID));
        HelperUtil.addEq(sql, params, "o." + KEY_STATUS, filters.get(KEY_STATUS));
        HelperUtil.addEq(sql, params, "o." + KEY_SCHEDULED_DATE, filters.get(KEY_SCHEDULED_DATE));
        HelperUtil.addSearch(sql, params, filters.get("search"), "o.patient_name", "o.test_name", "o.id");

        sql.append(" ORDER BY o.ordered_at DESC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getOrderById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList(ORDER_SELECT_SQL + " WHERE o.id = ?", id);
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

        String rawPayload = HelperUtil.strOrNull(data, "report_payload");
        String finalPayload = !HelperUtil.isBlank(rawPayload)
                ? normalizeReportPayload(rawPayload)
                : HelperUtil.strOrNull(order, "report_payload");
        String collectedAtVal = HelperUtil.strOrNull(data, "sample_collected_at");
        String finalCollectedAt = !HelperUtil.isBlank(collectedAtVal)
                ? collectedAtVal.trim()
                : HelperUtil.strOrNull(order, "sample_collected_at");
        String pathNameVal = HelperUtil.strOrNull(data, "pathologist_name");
        String finalPathName = !HelperUtil.isBlank(pathNameVal)
                ? pathNameVal.trim()
                : HelperUtil.strOrNull(order, "pathologist_name");
        String interpVal = HelperUtil.strOrNull(data, "report_interpretation");
        String finalInterp = !HelperUtil.isBlank(interpVal)
                ? interpVal.trim()
                : HelperUtil.strOrNull(order, "report_interpretation");

        if (HelperUtil.isBlank(finalResult) && !HelperUtil.isBlank(finalPayload)) {
            finalResult = summarizeReportPayload(finalPayload);
        }

        jdbc.update("""
                UPDATE lab_orders
                SET status = ?, result_value = ?, notes = ?, completed_at = ?,
                    report_payload = ?, sample_collected_at = ?, pathologist_name = ?, report_interpretation = ?
                WHERE id = ?
                """,
                status, finalResult, finalNotes, completedAt,
                finalPayload, finalCollectedAt, finalPathName, finalInterp, id);

        audit.log(user, "LAB_ORDER_STATUS_CHANGED", "lab", LAB_ORDER_PREFIX + id + " status updated to " + status);

        if (STATUS_COMPLETED.equals(status) && !HelperUtil.isBlank(finalResult)) {
            recordLabResult(order, finalResult, finalNotes, now);
        }

        return getOrderById(id);
    }

    public Map<String, Object> uploadReportFile(
            String id,
            MultipartFile file,
            String resultValue,
            String notes,
            String reportPayload,
            String sampleCollectedAt,
            String pathologistName,
            String reportInterpretation,
            boolean markCompleted,
            AuthUser user
    ) {
        boolean hasFile = file != null && !file.isEmpty();
        boolean hasPayload = !HelperUtil.isBlank(reportPayload);
        if (!hasFile && !hasPayload) {
            throw new ApiException("Please upload a report file (PDF, PNG, JPG, TXT) or enter structured pathology report values");
        }
        Map<String, Object> order = getOrderById(id);
        String now = HelperUtil.nowUtc();
        String uploader = user != null ? user.name() : "Laboratory Staff";

        String sanitizedName = HelperUtil.strOrNull(order, "report_file_name");
        String contentType = HelperUtil.strOrNull(order, "report_content_type");
        Object fileSize = order.get("report_file_size");
        String uploadedAt = HelperUtil.strOrNull(order, "report_uploaded_at");
        String uploadedBy = HelperUtil.strOrNull(order, "report_uploaded_by");

        if (hasFile) {
            if (file.getSize() > MAX_REPORT_BYTES) {
                throw new ApiException("Report file exceeds maximum size of 5 MB");
            }
            sanitizedName = sanitizeFileName(file.getOriginalFilename());
            contentType = resolveValidatedContentType(sanitizedName, file);
            byte[] bytes = readReportBytes(file);
            validateMagicBytes(sanitizedName, bytes);
            fileSize = (long) bytes.length;
            uploadedAt = now;
            uploadedBy = uploader;

            jdbc.update("DELETE FROM lab_report_files WHERE order_id = ?", id);
            jdbc.update("""
                    INSERT INTO lab_report_files (order_id, patient_id, file_name, content_type, file_size, file_data, uploaded_by, uploaded_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, order.get(KEY_PATIENT_ID), sanitizedName, contentType, (long) bytes.length, bytes, uploader, now);
        }

        String finalPayload = hasPayload
                ? normalizeReportPayload(reportPayload)
                : HelperUtil.strOrNull(order, "report_payload");
        String finalResult = !HelperUtil.isBlank(resultValue) ? resultValue.trim() : HelperUtil.strOrNull(order, "result_value");
        if (HelperUtil.isBlank(finalResult) && !HelperUtil.isBlank(finalPayload)) {
            finalResult = summarizeReportPayload(finalPayload);
        }
        String finalNotes = !HelperUtil.isBlank(notes) ? notes.trim() : HelperUtil.strOrNull(order, KEY_NOTES);
        String finalCollectedAt = !HelperUtil.isBlank(sampleCollectedAt)
                ? sampleCollectedAt.trim()
                : HelperUtil.strOrNull(order, "sample_collected_at");
        String finalPathName = !HelperUtil.isBlank(pathologistName)
                ? pathologistName.trim()
                : HelperUtil.strOrNull(order, "pathologist_name");
        String finalInterp = !HelperUtil.isBlank(reportInterpretation)
                ? reportInterpretation.trim()
                : HelperUtil.strOrNull(order, "report_interpretation");
        String nextStatus = markCompleted ? STATUS_COMPLETED : HelperUtil.str(order, KEY_STATUS, "in_analysis");
        String completedAt = markCompleted ? now : HelperUtil.strOrNull(order, "completed_at");

        jdbc.update("""
                UPDATE lab_orders
                SET status = ?, result_value = ?, notes = ?, completed_at = ?,
                    report_file_name = ?, report_content_type = ?, report_file_size = ?,
                    report_uploaded_at = ?, report_uploaded_by = ?,
                    report_payload = ?, sample_collected_at = ?, pathologist_name = ?, report_interpretation = ?
                WHERE id = ?
                """, nextStatus, finalResult, finalNotes, completedAt,
                sanitizedName, contentType, fileSize, uploadedAt, uploadedBy,
                finalPayload, finalCollectedAt, finalPathName, finalInterp, id);

        String actionDetail = hasFile
                ? "Report file '" + sanitizedName + "' uploaded for " + order.get("patient_name") + " (" + id + ")"
                : "Structured pathology report saved for " + order.get("patient_name") + " (" + id + ")";
        audit.log(user, "LAB_REPORT_UPLOADED", "lab", actionDetail);

        if (markCompleted) {
            String summary = !HelperUtil.isBlank(finalResult) ? finalResult : "Uploaded report file: " + sanitizedName;
            recordLabResult(order, summary, finalNotes, now);
        }

        return getOrderById(id);
    }

    private String normalizeReportPayload(String rawPayload) {
        String trimmed = rawPayload.trim();
        if (trimmed.getBytes(StandardCharsets.UTF_8).length > MAX_REPORT_PAYLOAD_BYTES) {
            throw new ApiException("Structured report payload exceeds maximum size of 64 KB");
        }
        try {
            Map<String, Object> parsed = objectMapper.readValue(trimmed, new TypeReference<>() {});
            if (parsed == null) {
                throw new ApiException("Structured report payload cannot be null");
            }
            return objectMapper.writeValueAsString(parsed);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new ApiException("Invalid structured pathology report JSON payload");
        }
    }

    private String summarizeReportPayload(String normalizedJson) {
        try {
            Map<String, Object> parsed = objectMapper.readValue(normalizedJson, new TypeReference<>() {});
            Object rawParams = parsed.get("parameters");
            if (!(rawParams instanceof List<?> params) || params.isEmpty()) {
                return null;
            }
            List<String> parts = new ArrayList<>();
            for (Object item : params) {
                if (!(item instanceof Map<?, ?> row)) {
                    continue;
                }
                Object name = row.get("name");
                Object value = row.get("value");
                if (name == null || value == null || String.valueOf(value).isBlank()) {
                    continue;
                }
                Object unit = row.get("unit");
                Object flag = row.get("flag");
                String flagSuffix = flag != null && ("H".equals(flag) || "L".equals(flag)) ? " [" + flag + "]" : "";
                String unitSuffix = unit != null && !String.valueOf(unit).isBlank() ? " " + unit : "";
                parts.add(name + ": " + value + unitSuffix + flagSuffix);
                if (parts.size() >= 6) {
                    break;
                }
            }
            return parts.isEmpty() ? null : String.join(", ", parts);
        } catch (Exception ex) {
            return null;
        }
    }

    public LabReportFile getReportFile(String id) {
        List<LabReportFile> rows = jdbc.query(
                "SELECT file_name, content_type, file_data FROM lab_report_files WHERE order_id = ?",
                (rs, rowNum) -> new LabReportFile(rs.getString("file_name"), rs.getString("content_type"), rs.getBytes("file_data")),
                id
        );
        if (rows.isEmpty()) {
            throw new ApiException(404, "No uploaded report file found for lab order '" + id + "'");
        }
        return rows.get(0);
    }

    private void recordLabResult(Map<String, Object> order, String resultSummary, String finalNotes, String now) {
        jdbc.update("""
                INSERT INTO medical_records (id, patient_id, doctor_id, doctor_name, record_type, diagnosis, notes, created_at)
                VALUES (?, ?, ?, ?, 'lab_result', ?, ?, ?)
                """,
                HelperUtil.generateId("REC"),
                order.get(KEY_PATIENT_ID),
                order.get(KEY_DOCTOR_ID),
                order.get("doctor_name"),
                "Diagnostic Lab Report: " + order.get("test_name"),
                "Result: " + resultSummary + " (Reference: " + HelperUtil.str(order, KEY_NORMAL_RANGE, "Standard") + "). " + (finalNotes != null ? finalNotes : ""),
                now
        );
    }

    private String sanitizeFileName(String rawName) {
        String normalized = rawName == null ? "lab-report.pdf" : rawName.replace('\\', '/');
        int slash = normalized.lastIndexOf('/');
        String base = slash >= 0 ? normalized.substring(slash + 1) : normalized;
        String clean = base.replaceAll("[^A-Za-z0-9._-]", "_");
        if (clean.isEmpty() || clean.startsWith(".")) {
            clean = "lab-report" + clean;
        }
        return clean.length() > 100 ? clean.substring(clean.length() - 100) : clean;
    }

    private String resolveValidatedContentType(String sanitizedName, MultipartFile file) {
        String lower = sanitizedName.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> entry : ALLOWED_REPORT_TYPES.entrySet()) {
            if (lower.endsWith(entry.getKey())) {
                return entry.getValue();
            }
        }
        throw new ApiException("Unsupported report file type (" + file.getOriginalFilename() + "). Allowed: PDF, PNG, JPG, TXT");
    }

    private byte[] readReportBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new ApiException(400, "Failed to read uploaded report file");
        }
    }

    private void validateMagicBytes(String sanitizedName, byte[] bytes) {
        String lower = sanitizedName.toLowerCase(Locale.ROOT);
        boolean valid;
        if (lower.endsWith(".pdf")) {
            valid = bytes.length >= 5 && bytes[0] == '%' && bytes[1] == 'P' && bytes[2] == 'D' && bytes[3] == 'F' && bytes[4] == '-';
        } else if (lower.endsWith(".png")) {
            valid = bytes.length >= 4 && (bytes[0] & 0xFF) == 0x89 && bytes[1] == 'P' && bytes[2] == 'N' && bytes[3] == 'G';
        } else if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            valid = bytes.length >= 3 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8 && (bytes[2] & 0xFF) == 0xFF;
        } else {
            valid = containsNoNullByte(bytes);
        }
        if (!valid) {
            throw new ApiException("Uploaded file contents do not match the declared file extension");
        }
    }

    private boolean containsNoNullByte(byte[] bytes) {
        for (byte b : bytes) {
            if (b == 0) {
                return false;
            }
        }
        return true;
    }

    public Map<String, Object> deleteOrder(String id, AuthUser user) {
        Map<String, Object> order = getOrderById(id);
        if (STATUS_COMPLETED.equals(order.get(KEY_STATUS))) {
            throw new ApiException("Cannot delete completed diagnostic test results");
        }
        jdbc.update("DELETE FROM lab_report_files WHERE order_id = ?", id);
        jdbc.update("DELETE FROM lab_orders WHERE id = ?", id);
        audit.log(user, "LAB_ORDER_DELETED", "lab", LAB_ORDER_PREFIX + id + " deleted");
        return Map.of("success", true, "message", LAB_ORDER_PREFIX + id + " removed");
    }
}
