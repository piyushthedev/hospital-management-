package com.hospital.management.controller;

import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.StaffService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/staff")
public class StaffController {

    private final StaffService staffService;

    public StaffController(StaffService staffService) {
        this.staffService = staffService;
    }

    @GetMapping
    public Map<String, Object> getAll(@RequestParam Map<String, String> params) {
        return ApiResponseUtil.okList(staffService.getAll(params));
    }

    @GetMapping("/roster")
    public Map<String, Object> getRoster() {
        return ApiResponseUtil.ok(staffService.getRoster());
    }

    @GetMapping("/{id}")
    public Map<String, Object> getById(@PathVariable String id) {
        return ApiResponseUtil.ok(staffService.getById(id));
    }

    @PostMapping
    @RequireRole({"admin"})
    public ResponseEntity<Map<String, Object>> create(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(ApiResponseUtil.ok("Staff member added successfully", staffService.create(body, AuthUser.fromRequest(req))));
    }

    @PutMapping("/{id}")
    @RequireRole({"admin"})
    public Map<String, Object> update(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return ApiResponseUtil.ok("Staff profile updated", staffService.update(id, body, AuthUser.fromRequest(req)));
    }

    @DeleteMapping("/{id}")
    @RequireRole({"admin"})
    public Map<String, Object> delete(HttpServletRequest req, @PathVariable String id) {
        return staffService.delete(id, AuthUser.fromRequest(req));
    }
}
