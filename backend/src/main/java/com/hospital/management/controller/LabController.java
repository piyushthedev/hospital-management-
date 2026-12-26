package com.hospital.management.controller;

import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.HelperUtil;
import com.hospital.management.service.LabService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/lab")
public class LabController {

    private final LabService labService;
    private final JdbcTemplate jdbc;

    public LabController(LabService labService, JdbcTemplate jdbc) {
        this.labService = labService;
        this.jdbc = jdbc;
    }

    @GetMapping("/tests")
    public Map<String, Object> getAllTests() {
        return ApiResponseUtil.okList(labService.getAllTests());
    }

    @PostMapping("/tests")
    @RequireRole({"admin"})
    public ResponseEntity<Map<String, Object>> createTest(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(ApiResponseUtil.ok(labService.createTest(body, AuthUser.fromRequest(req))));
    }

    @GetMapping("/orders")
    public Map<String, Object> getAllOrders(HttpServletRequest req, @RequestParam Map<String, String> params) {
        AuthUser user = AuthUser.fromRequest(req);
        Map<String, String> filters = ApiResponseUtil.scopeFiltersToPatient(jdbc, user, params);
        java.util.List<Map<String, Object>> orders = labService.getAllOrders(filters);
        if (user != null && ApiResponseUtil.ROLE_PATIENT.equals(user.role())) {
            orders = orders.stream().map(LabController::redactUnpublishedForPatient).toList();
        }
        return ApiResponseUtil.okList(orders);
    }

    @GetMapping("/orders/{id}")
    public Map<String, Object> getOrderById(HttpServletRequest req, @PathVariable String id) {
        AuthUser user = AuthUser.fromRequest(req);
        Map<String, Object> order = labService.getOrderById(id);
        ApiResponseUtil.assertPatientOwnsRecord(jdbc, user,
                order.get(ApiResponseUtil.KEY_PATIENT_ID), "Access denied to another patient's lab report");
        if (user != null && ApiResponseUtil.ROLE_PATIENT.equals(user.role())) {
            order = redactUnpublishedForPatient(order);
        }
        return ApiResponseUtil.ok(order);
    }

    private static Map<String, Object> redactUnpublishedForPatient(Map<String, Object> raw) {
        if ("completed".equals(String.valueOf(raw.get("status")))) {
            return raw;
        }
        Map<String, Object> copy = new java.util.LinkedHashMap<>(raw);
        copy.put("result_value", null);
        copy.put("report_payload", null);
        copy.put("report_interpretation", null);
        copy.put("report_file_name", null);
        copy.put("report_content_type", null);
        copy.put("report_file_size", null);
        copy.put("notes", null);
        return copy;
    }

    @PostMapping("/orders")
    public ResponseEntity<Map<String, Object>> createOrder(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        AuthUser user = AuthUser.fromRequest(req);
        Map<String, Object> payload = ApiResponseUtil.scopeBodyToPatient(jdbc, user, body);
        if (ApiResponseUtil.ROLE_PATIENT.equals(user.role())) {
            ApiResponseUtil.assertPatientOwnsRecord(jdbc, user,
                    payload.get(ApiResponseUtil.KEY_PATIENT_ID), "Patient profile not linked for lab booking");
        }
        return ResponseEntity.status(201).body(ApiResponseUtil.ok("Lab test slot booked successfully", labService.createOrder(payload, user)));
    }

    @PutMapping("/orders/{id}/status")
    @RequireRole({"admin", "doctor", "staff", "lab_staff"})
    public Map<String, Object> updateOrderStatus(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        String status = HelperUtil.str(body, "status", "");
        return ApiResponseUtil.ok(labService.updateOrderStatus(id, status, body, AuthUser.fromRequest(req)));
    }

    @PostMapping(value = "/orders/{id}/report", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequireRole({"lab_staff", "admin", "doctor", "staff"})
    public Map<String, Object> uploadReport(
            HttpServletRequest req,
            @PathVariable String id,
            @RequestParam(value = "file", required = false) MultipartFile file,
            @RequestParam(value = "result_value", required = false) String resultValue,
            @RequestParam(value = "notes", required = false) String notes,
            @RequestParam(value = "report_payload", required = false) String reportPayload,
            @RequestParam(value = "sample_collected_at", required = false) String sampleCollectedAt,
            @RequestParam(value = "pathologist_name", required = false) String pathologistName,
            @RequestParam(value = "report_interpretation", required = false) String reportInterpretation,
            @RequestParam(value = "mark_completed", defaultValue = "true") boolean markCompleted
    ) {
        return ApiResponseUtil.ok(
                "Lab report saved successfully",
                labService.uploadReportFile(
                        id, file, resultValue, notes, reportPayload,
                        sampleCollectedAt, pathologistName, reportInterpretation,
                        markCompleted, AuthUser.fromRequest(req)
                )
        );
    }

    @GetMapping("/orders/{id}/report")
    public ResponseEntity<byte[]> downloadReport(HttpServletRequest req, @PathVariable String id) {
        AuthUser user = AuthUser.fromRequest(req);
        Map<String, Object> order = labService.getOrderById(id);
        ApiResponseUtil.assertPatientOwnsRecord(jdbc, user,
                order.get(ApiResponseUtil.KEY_PATIENT_ID), "Access denied to another patient's lab report file");
        if (user != null && ApiResponseUtil.ROLE_PATIENT.equals(user.role())
                && !"completed".equals(String.valueOf(order.get("status")))) {
            throw new com.hospital.management.security.ApiException(403, "Report is not yet verified and published for patient download");
        }
        LabService.LabReportFile report = labService.getReportFile(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(report.contentType()))
                .cacheControl(CacheControl.noStore().cachePrivate())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(report.fileName()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(report.data());
    }

    @DeleteMapping("/orders/{id}")
    @RequireRole({"admin"})
    public Map<String, Object> deleteOrder(HttpServletRequest req, @PathVariable String id) {
        return labService.deleteOrder(id, AuthUser.fromRequest(req));
    }
}
