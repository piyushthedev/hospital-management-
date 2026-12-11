package com.hospital.management.controller;

import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.HelperUtil;
import com.hospital.management.service.LabService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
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
        List<Map<String, Object>> tests = labService.getAllTests();
        return Map.of("success", true, "count", tests.size(), "data", tests);
    }

    @PostMapping("/tests")
    @RequireRole({"admin"})
    public ResponseEntity<Map<String, Object>> createTest(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(Map.of("success", true, "data", labService.createTest(body, AuthUser.fromRequest(req))));
    }

    @GetMapping("/orders")
    public Map<String, Object> getAllOrders(HttpServletRequest req, @RequestParam Map<String, String> params) {
        Map<String, String> filters = new LinkedHashMap<>(params);
        AuthUser user = AuthUser.fromRequest(req);
        if (user != null && "patient".equals(user.role())) {
            List<Map<String, Object>> pats = jdbc.queryForList("SELECT id FROM patients WHERE user_id = ? OR LOWER(email) = LOWER(?)", user.id(), user.email());
            if (!pats.isEmpty()) {
                filters.put("patient_id", String.valueOf(pats.get(0).get("id")));
            }
        }
        List<Map<String, Object>> orders = labService.getAllOrders(filters);
        return Map.of("success", true, "count", orders.size(), "data", orders);
    }

    @GetMapping("/orders/{id}")
    public Map<String, Object> getOrderById(@PathVariable String id) {
        return Map.of("success", true, "data", labService.getOrderById(id));
    }

    @PostMapping("/orders")
    @RequireRole({"admin", "doctor", "staff"})
    public ResponseEntity<Map<String, Object>> createOrder(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(Map.of("success", true, "data", labService.createOrder(body, AuthUser.fromRequest(req))));
    }

    @PutMapping("/orders/{id}/status")
    @RequireRole({"admin", "doctor", "staff"})
    public Map<String, Object> updateOrderStatus(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        String status = HelperUtil.str(body, "status", "");
        return Map.of("success", true, "data", labService.updateOrderStatus(id, status, body, AuthUser.fromRequest(req)));
    }

    @DeleteMapping("/orders/{id}")
    @RequireRole({"admin"})
    public Map<String, Object> deleteOrder(HttpServletRequest req, @PathVariable String id) {
        return labService.deleteOrder(id, AuthUser.fromRequest(req));
    }
}
