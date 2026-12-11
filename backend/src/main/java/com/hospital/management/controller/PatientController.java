package com.hospital.management.controller;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.PatientService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/patients")
public class PatientController {

    private final PatientService patientService;

    public PatientController(PatientService patientService) {
        this.patientService = patientService;
    }

    @GetMapping
    @RequireRole({"admin", "doctor", "staff", "accountant"})
    public Map<String, Object> getAll(@RequestParam Map<String, String> params) {
        List<Map<String, Object>> list = patientService.getAll(params);
        return Map.of("success", true, "count", list.size(), "data", list);
    }

    @GetMapping("/{id}")
    public Map<String, Object> getById(HttpServletRequest req, @PathVariable String id) {
        AuthUser user = AuthUser.fromRequest(req);
        Map<String, Object> patient = patientService.getById(id);
        if (user != null && "patient".equals(user.role())) {
            String patUserId = patient.get("user_id") != null ? String.valueOf(patient.get("user_id")) : "";
            String patEmail = patient.get("email") != null ? String.valueOf(patient.get("email")) : "";
            if (!user.id().equals(patUserId) && !user.email().equalsIgnoreCase(patEmail)) {
                throw new ApiException(403, "Access forbidden: You may only view your own patient file");
            }
        }
        return Map.of("success", true, "data", patient);
    }

    @PostMapping
    @RequireRole({"admin", "staff", "doctor"})
    public ResponseEntity<Map<String, Object>> create(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(Map.of("success", true, "message", "Patient registered successfully", "data", patientService.create(body, AuthUser.fromRequest(req))));
    }

    @PutMapping("/{id}")
    @RequireRole({"admin", "staff", "doctor"})
    public Map<String, Object> update(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return Map.of("success", true, "message", "Patient information updated", "data", patientService.update(id, body, AuthUser.fromRequest(req)));
    }

    @PostMapping("/{id}/admit")
    @RequireRole({"admin", "staff", "doctor"})
    public Map<String, Object> admit(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return Map.of("success", true, "message", "Patient admitted successfully", "data", patientService.admit(id, body, AuthUser.fromRequest(req)));
    }

    @PostMapping("/{id}/discharge")
    @RequireRole({"admin", "staff", "doctor"})
    public Map<String, Object> discharge(HttpServletRequest req, @PathVariable String id, @RequestBody(required = false) Map<String, Object> body) {
        return Map.of("success", true, "message", "Patient discharged successfully", "data", patientService.discharge(id, body != null ? body : Map.of(), AuthUser.fromRequest(req)));
    }

    @PostMapping("/{id}/records")
    @RequireRole({"admin", "doctor", "staff"})
    public ResponseEntity<Map<String, Object>> addMedicalRecord(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(Map.of("success", true, "message", "Medical record added successfully", "data", patientService.addMedicalRecord(id, body, AuthUser.fromRequest(req))));
    }

    @DeleteMapping("/{id}")
    @RequireRole({"admin"})
    public Map<String, Object> delete(HttpServletRequest req, @PathVariable String id) {
        return patientService.delete(id, AuthUser.fromRequest(req));
    }
}
