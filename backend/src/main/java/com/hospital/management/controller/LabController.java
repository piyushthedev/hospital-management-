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
        Map<String, String> filters = ApiResponseUtil.scopeFiltersToPatient(jdbc, AuthUser.fromRequest(req), params);
        return ApiResponseUtil.okList(labService.getAllOrders(filters));
    }

    @GetMapping("/orders/{id}")
    public Map<String, Object> getOrderById(HttpServletRequest req, @PathVariable String id) {
        Map<String, Object> order = labService.getOrderById(id);
        ApiResponseUtil.assertPatientOwnsRecord(jdbc, AuthUser.fromRequest(req),
                order.get(ApiResponseUtil.KEY_PATIENT_ID), "Access denied to another patient's lab report");
        return ApiResponseUtil.ok(order);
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
        Map<String, Object> order = labService.getOrderById(id);
        ApiResponseUtil.assertPatientOwnsRecord(jdbc, AuthUser.fromRequest(req),
                order.get(ApiResponseUtil.KEY_PATIENT_ID), "Access denied to another patient's lab report file");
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
