package com.hospital.management.controller;

import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.HelperUtil;
import com.hospital.management.service.PharmacyService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/pharmacy")
public class PharmacyController {

    private final PharmacyService pharmacyService;
    private final JdbcTemplate jdbc;

    public PharmacyController(PharmacyService pharmacyService, JdbcTemplate jdbc) {
        this.pharmacyService = pharmacyService;
        this.jdbc = jdbc;
    }

    @GetMapping("/metrics")
    public Map<String, Object> getMetrics() {
        return Map.of("success", true, "data", pharmacyService.getSummaryMetrics());
    }

    @GetMapping("/medicines")
    public Map<String, Object> getAllMedicines(@RequestParam Map<String, String> params) {
        List<Map<String, Object>> meds = pharmacyService.getAllMedicines(params);
        return Map.of("success", true, "count", meds.size(), "data", meds);
    }

    @GetMapping("/medicines/{id}")
    public Map<String, Object> getMedicineById(@PathVariable String id) {
        return Map.of("success", true, "data", pharmacyService.getMedicineById(id));
    }

    @PostMapping("/medicines")
    @RequireRole({"admin", "staff"})
    public ResponseEntity<Map<String, Object>> createMedicine(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(Map.of("success", true, "data", pharmacyService.createMedicine(body, AuthUser.fromRequest(req))));
    }

    @PutMapping("/medicines/{id}")
    @RequireRole({"admin", "staff"})
    public Map<String, Object> updateMedicine(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return Map.of("success", true, "data", pharmacyService.updateMedicine(id, body, AuthUser.fromRequest(req)));
    }

    @PostMapping("/medicines/{id}/adjust-stock")
    @RequireRole({"admin", "staff"})
    public Map<String, Object> adjustStock(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return Map.of("success", true, "data", pharmacyService.adjustStock(id, body, AuthUser.fromRequest(req)));
    }

    @GetMapping("/prescriptions")
    public Map<String, Object> getAllPrescriptions(HttpServletRequest req, @RequestParam Map<String, String> params) {
        Map<String, String> filters = new LinkedHashMap<>(params);
        AuthUser user = AuthUser.fromRequest(req);
        if (user != null && "patient".equals(user.role())) {
            List<Map<String, Object>> pats = jdbc.queryForList("SELECT id FROM patients WHERE user_id = ? OR LOWER(email) = LOWER(?)", user.id(), user.email());
            if (!pats.isEmpty()) {
                filters.put("patient_id", String.valueOf(pats.get(0).get("id")));
            }
        }
        List<Map<String, Object>> list = pharmacyService.getAllPrescriptions(filters);
        return Map.of("success", true, "count", list.size(), "data", list);
    }

    @GetMapping("/prescriptions/{id}")
    public Map<String, Object> getPrescriptionById(@PathVariable String id) {
        return Map.of("success", true, "data", pharmacyService.getPrescriptionById(id));
    }

    @PostMapping("/prescriptions")
    @RequireRole({"admin", "doctor"})
    public ResponseEntity<Map<String, Object>> createPrescription(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(Map.of("success", true, "data", pharmacyService.createPrescription(body, AuthUser.fromRequest(req))));
    }

    @PostMapping("/prescriptions/{id}/dispense")
    @RequireRole({"admin", "staff"})
    public Map<String, Object> dispensePrescription(HttpServletRequest req, @PathVariable String id) {
        return Map.of("success", true, "data", pharmacyService.dispensePrescription(id, AuthUser.fromRequest(req)));
    }

    @PutMapping("/prescriptions/{id}/cancel")
    @RequireRole({"admin", "doctor"})
    public Map<String, Object> cancelPrescription(HttpServletRequest req, @PathVariable String id, @RequestBody(required = false) Map<String, Object> body) {
        String reason = body != null ? HelperUtil.str(body, "reason", "") : "";
        return Map.of("success", true, "data", pharmacyService.cancelPrescription(id, reason, AuthUser.fromRequest(req)));
    }
}
