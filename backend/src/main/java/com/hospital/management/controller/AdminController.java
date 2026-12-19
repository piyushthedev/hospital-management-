package com.hospital.management.controller;

import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.AdminService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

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
        return ApiResponseUtil.ok(adminService.getOverview());
    }

    @GetMapping("/audit-logs")
    @RequireRole({"admin"})
    public Map<String, Object> getAuditLogs(@RequestParam Map<String, String> params) {
        return ApiResponseUtil.okList(adminService.getAuditLogs(params));
    }

    @GetMapping("/settings")
    @RequireRole({"admin"})
    public Map<String, Object> getSettings() {
        return ApiResponseUtil.ok(adminService.getSettings());
    }

    @PutMapping("/settings")
    @RequireRole({"admin"})
    public Map<String, Object> updateSettings(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ApiResponseUtil.ok("Settings updated successfully", adminService.updateSettings(body, AuthUser.fromRequest(req)));
    }

    @GetMapping("/beds")
    @RequireRole({"admin", "staff", "doctor"})
    public Map<String, Object> getBeds(@RequestParam Map<String, String> params) {
        return ApiResponseUtil.okList(adminService.getBeds(params));
    }

    @PostMapping("/beds")
    @RequireRole({"admin"})
    public ResponseEntity<Map<String, Object>> createBed(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(ApiResponseUtil.ok("Bed added successfully", adminService.createBed(body, AuthUser.fromRequest(req))));
    }

    @PutMapping("/beds/{id}")
    @RequireRole({"admin", "staff"})
    public Map<String, Object> updateBed(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return ApiResponseUtil.ok("Bed updated successfully", adminService.updateBed(id, body, AuthUser.fromRequest(req)));
    }

    @GetMapping("/users")
    @RequireRole({"admin"})
    public Map<String, Object> getUsers() {
        return ApiResponseUtil.okList(adminService.getUsers());
    }

    @PostMapping("/users")
    @RequireRole({"admin"})
    public ResponseEntity<Map<String, Object>> createUser(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(ApiResponseUtil.ok("User created successfully", adminService.createUser(body, AuthUser.fromRequest(req))));
    }

    @PutMapping("/users/{id}/status")
    @RequireRole({"admin"})
    public Map<String, Object> toggleUserStatus(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return adminService.toggleUserStatus(id, parseActiveFlag(body.get("is_active")), AuthUser.fromRequest(req));
    }

    @PostMapping("/users/{id}/reset-password")
    @RequireRole({"admin"})
    public Map<String, Object> resetUserPassword(HttpServletRequest req, @PathVariable String id, @RequestBody(required = false) Map<String, Object> body) {
        String tempPass = body != null && body.get("temp_password") != null ? String.valueOf(body.get("temp_password")) : "";
        return adminService.resetUserPassword(id, tempPass, AuthUser.fromRequest(req));
    }

    private static boolean parseActiveFlag(Object activeObj) {
        if (activeObj instanceof Boolean b) {
            return b;
        }
        if (activeObj instanceof Number n) {
            return n.intValue() != 0;
        }
        String text = String.valueOf(activeObj);
        return "true".equalsIgnoreCase(text) || "1".equals(text);
    }
}
