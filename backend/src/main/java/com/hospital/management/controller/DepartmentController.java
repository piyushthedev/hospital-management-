package com.hospital.management.controller;

import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.DepartmentService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/departments")
public class DepartmentController {

    private final DepartmentService departmentService;

    public DepartmentController(DepartmentService departmentService) {
        this.departmentService = departmentService;
    }

    @GetMapping
    public Map<String, Object> getAll() {
        List<Map<String, Object>> list = departmentService.getAll();
        return Map.of("success", true, "count", list.size(), "data", list);
    }

    @GetMapping("/{id}")
    public Map<String, Object> getById(@PathVariable String id) {
        return Map.of("success", true, "data", departmentService.getById(id));
    }

    @PostMapping
    @RequireRole({"admin"})
    public ResponseEntity<Map<String, Object>> create(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(Map.of("success", true, "message", "Department created successfully", "data", departmentService.create(body, AuthUser.fromRequest(req))));
    }

    @PutMapping("/{id}")
    @RequireRole({"admin"})
    public Map<String, Object> update(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return Map.of("success", true, "message", "Department updated successfully", "data", departmentService.update(id, body, AuthUser.fromRequest(req)));
    }

    @DeleteMapping("/{id}")
    @RequireRole({"admin"})
    public Map<String, Object> delete(HttpServletRequest req, @PathVariable String id) {
        return departmentService.delete(id, AuthUser.fromRequest(req));
    }
}
