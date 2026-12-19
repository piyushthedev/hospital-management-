package com.hospital.management.controller;

import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.HelperUtil;
import com.hospital.management.service.LabService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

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
    @RequireRole({"admin", "doctor", "staff"})
    public Map<String, Object> updateOrderStatus(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        String status = HelperUtil.str(body, "status", "");
        return ApiResponseUtil.ok(labService.updateOrderStatus(id, status, body, AuthUser.fromRequest(req)));
    }

    @DeleteMapping("/orders/{id}")
    @RequireRole({"admin"})
    public Map<String, Object> deleteOrder(HttpServletRequest req, @PathVariable String id) {
        return labService.deleteOrder(id, AuthUser.fromRequest(req));
    }
}
