package com.hospital.management.controller;

import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.DoctorService;
import com.hospital.management.service.HelperUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/doctors")
public class DoctorController {

    private final DoctorService doctorService;

    public DoctorController(DoctorService doctorService) {
        this.doctorService = doctorService;
    }

    @GetMapping
    public Map<String, Object> getAll(@RequestParam Map<String, String> params) {
        return ApiResponseUtil.okList(doctorService.getAll(params));
    }

    @GetMapping("/{id}")
    public Map<String, Object> getById(@PathVariable String id) {
        return ApiResponseUtil.ok(doctorService.getById(id));
    }

    @GetMapping("/{id}/schedule")
    public Map<String, Object> getSchedule(@PathVariable String id, @RequestParam(required = false) String date) {
        return ApiResponseUtil.ok(doctorService.getSchedule(id, date));
    }

    @PostMapping
    @RequireRole({"admin"})
    public ResponseEntity<Map<String, Object>> create(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(ApiResponseUtil.ok("Doctor profile created successfully", doctorService.create(body, AuthUser.fromRequest(req))));
    }

    @PutMapping("/{id}")
    @RequireRole({"admin", "doctor"})
    public Map<String, Object> update(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return ApiResponseUtil.ok("Doctor profile updated", doctorService.update(id, body, AuthUser.fromRequest(req)));
    }

    @PutMapping("/{id}/availability")
    @RequireRole({"admin", "doctor"})
    public Map<String, Object> updateAvailability(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return ApiResponseUtil.ok("Availability status updated", doctorService.updateAvailability(id, HelperUtil.str(body, "status", ""), AuthUser.fromRequest(req)));
    }

    @DeleteMapping("/{id}")
    @RequireRole({"admin"})
    public Map<String, Object> delete(HttpServletRequest req, @PathVariable String id) {
        return doctorService.delete(id, AuthUser.fromRequest(req));
    }
}
