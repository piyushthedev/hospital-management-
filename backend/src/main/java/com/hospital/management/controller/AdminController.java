package com.hospital.management.controller;

import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.AdminService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/overview")
    @RequireRole({"admin", "doctor", "staff", "accountant"})
    public Map<String, Object> getOverview() {
        return Map.of("success", true, "data", adminService.getOverview());
    }

    @GetMapping("/audit-logs")
    @RequireRole({"admin"})
    public Map<String, Object> getAuditLogs(@RequestParam Map<String, String> params) {
        List<Map<String, Object>> logs = adminService.getAuditLogs(params);
        return Map.of("success", true, "count", logs.size(), "data", logs);
    }

    @GetMapping("/settings")
    @RequireRole({"admin"})
    public Map<String, Object> getSettings() {
        return Map.of("success", true, "data", adminService.getSettings());
    }

    @PutMapping("/settings")
    @RequireRole({"admin"})
    public Map<String, Object> updateSettings(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return Map.of("success", true, "message", "Settings updated successfully", "data", adminService.updateSettings(body, AuthUser.fromRequest(req)));
    }

    @GetMapping("/beds")
    @RequireRole({"admin", "staff", "doctor"})
    public Map<String, Object> getBeds(@RequestParam Map<String, String> params) {
        List<Map<String, Object>> beds = adminService.getBeds(params);
        return Map.of("success", true, "count", beds.size(), "data", beds);
    }

    @PostMapping("/beds")
    @RequireRole({"admin"})
    public ResponseEntity<Map<String, Object>> createBed(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(Map.of("success", true, "message", "Bed added successfully", "data", adminService.createBed(body, AuthUser.fromRequest(req))));
    }

    @PutMapping("/beds/{id}")
    @RequireRole({"admin", "staff"})
    public Map<String, Object> updateBed(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return Map.of("success", true, "message", "Bed updated successfully", "data", adminService.updateBed(id, body, AuthUser.fromRequest(req)));
    }

    @GetMapping("/users")
    @RequireRole({"admin"})
    public Map<String, Object> getUsers() {
        List<Map<String, Object>> users = adminService.getUsers();
        return Map.of("success", true, "count", users.size(), "data", users);
    }

    @PostMapping("/users")
    @RequireRole({"admin"})
    public ResponseEntity<Map<String, Object>> createUser(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(Map.of("success", true, "message", "User created successfully", "data", adminService.createUser(body, AuthUser.fromRequest(req))));
    }

    @PutMapping("/users/{id}/status")
    @RequireRole({"admin"})
    public Map<String, Object> toggleUserStatus(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        Object activeObj = body.get("is_active");
        boolean active = activeObj instanceof Boolean b ? b : (activeObj instanceof Number n ? n.intValue() != 0 : "true".equalsIgnoreCase(String.valueOf(activeObj)) || "1".equals(String.valueOf(activeObj)));
        return adminService.toggleUserStatus(id, active, AuthUser.fromRequest(req));
    }
}
