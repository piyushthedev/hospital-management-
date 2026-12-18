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
    public Map<String, Object> getOrderById(@PathVariable String id) {
        return ApiResponseUtil.ok(labService.getOrderById(id));
    }

    @PostMapping("/orders")
    @RequireRole({"admin", "doctor", "staff"})
    public ResponseEntity<Map<String, Object>> createOrder(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(ApiResponseUtil.ok(labService.createOrder(body, AuthUser.fromRequest(req))));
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
