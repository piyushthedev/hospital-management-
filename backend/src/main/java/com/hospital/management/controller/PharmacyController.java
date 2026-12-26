package com.hospital.management.controller;

import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.HelperUtil;
import com.hospital.management.service.PharmacyService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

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
        return ApiResponseUtil.ok(pharmacyService.getSummaryMetrics());
    }

    @GetMapping("/medicines")
    public Map<String, Object> getAllMedicines(@RequestParam Map<String, String> params) {
        return ApiResponseUtil.okList(pharmacyService.getAllMedicines(params));
    }

    @GetMapping("/medicines/{id}")
    public Map<String, Object> getMedicineById(@PathVariable String id) {
        return ApiResponseUtil.ok(pharmacyService.getMedicineById(id));
    }

    @PostMapping("/medicines")
    @RequireRole({"admin", "staff", "pharmacist"})
    public ResponseEntity<Map<String, Object>> createMedicine(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(ApiResponseUtil.ok(pharmacyService.createMedicine(body, AuthUser.fromRequest(req))));
    }

    @PutMapping("/medicines/{id}")
    @RequireRole({"admin", "staff", "pharmacist"})
    public Map<String, Object> updateMedicine(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return ApiResponseUtil.ok(pharmacyService.updateMedicine(id, body, AuthUser.fromRequest(req)));
    }

    @PostMapping("/medicines/{id}/adjust-stock")
    @RequireRole({"admin", "staff", "pharmacist"})
    public Map<String, Object> adjustStock(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return ApiResponseUtil.ok(pharmacyService.adjustStock(id, body, AuthUser.fromRequest(req)));
    }

    @GetMapping("/prescriptions")
    public Map<String, Object> getAllPrescriptions(HttpServletRequest req, @RequestParam Map<String, String> params) {
        Map<String, String> filters = ApiResponseUtil.scopeFiltersToPatient(jdbc, AuthUser.fromRequest(req), params);
        return ApiResponseUtil.okList(pharmacyService.getAllPrescriptions(filters));
    }

    @GetMapping("/prescriptions/{id}")
    public Map<String, Object> getPrescriptionById(HttpServletRequest req, @PathVariable String id) {
        Map<String, Object> rx = pharmacyService.getPrescriptionById(id);
        ApiResponseUtil.assertPatientOwnsRecord(jdbc, AuthUser.fromRequest(req),
                rx.get(ApiResponseUtil.KEY_PATIENT_ID), "Access denied: You may only view your own prescriptions");
        return ApiResponseUtil.ok(rx);
    }

    @PostMapping("/prescriptions")
    @RequireRole({"admin", "doctor"})
    public ResponseEntity<Map<String, Object>> createPrescription(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(ApiResponseUtil.ok(pharmacyService.createPrescription(body, AuthUser.fromRequest(req))));
    }

    @PostMapping("/prescriptions/{id}/dispense")
    @RequireRole({"admin", "staff", "pharmacist"})
    public Map<String, Object> dispensePrescription(HttpServletRequest req, @PathVariable String id) {
        return ApiResponseUtil.ok(pharmacyService.dispensePrescription(id, AuthUser.fromRequest(req)));
    }

    @PutMapping("/prescriptions/{id}/cancel")
    @RequireRole({"admin", "doctor"})
    public Map<String, Object> cancelPrescription(HttpServletRequest req, @PathVariable String id, @RequestBody(required = false) Map<String, Object> body) {
        String reason = body != null ? HelperUtil.str(body, "reason", "") : "";
        return ApiResponseUtil.ok(pharmacyService.cancelPrescription(id, reason, AuthUser.fromRequest(req)));
    }

    @GetMapping("/bills")
    public Map<String, Object> getAllBills(HttpServletRequest req, @RequestParam Map<String, String> params) {
        Map<String, String> filters = ApiResponseUtil.scopeFiltersToPatient(jdbc, AuthUser.fromRequest(req), params);
        return ApiResponseUtil.okList(pharmacyService.getAllBills(filters));
    }

    @GetMapping("/bills/{id}")
    public Map<String, Object> getBillById(HttpServletRequest req, @PathVariable String id) {
        Map<String, Object> bill = pharmacyService.getBillById(id);
        ApiResponseUtil.assertPatientOwnsRecord(jdbc, AuthUser.fromRequest(req),
                bill.get(ApiResponseUtil.KEY_PATIENT_ID), "Access denied to another patient's pharmacy bill");
        return ApiResponseUtil.ok(bill);
    }

    @PostMapping("/bills")
    @RequireRole({"admin", "staff", "pharmacist", "accountant"})
    public ResponseEntity<Map<String, Object>> createBill(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(ApiResponseUtil.ok(
                "Pharmacy bill generated successfully",
                pharmacyService.createBill(body, AuthUser.fromRequest(req))
        ));
    }
}
