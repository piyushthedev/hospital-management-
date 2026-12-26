package com.hospital.management.controller;

import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.AppointmentService;
import com.hospital.management.service.HelperUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {

    private final AppointmentService appointmentService;
    private final JdbcTemplate jdbc;

    public AppointmentController(AppointmentService appointmentService, JdbcTemplate jdbc) {
        this.appointmentService = appointmentService;
        this.jdbc = jdbc;
    }

    @GetMapping
    public Map<String, Object> getAll(HttpServletRequest req, @RequestParam Map<String, String> params) {
        Map<String, String> filters = ApiResponseUtil.scopeFiltersToPatient(jdbc, AuthUser.fromRequest(req), params);
        return ApiResponseUtil.okList(appointmentService.getAll(filters));
    }

    @GetMapping("/{id}")
    public Map<String, Object> getById(HttpServletRequest req, @PathVariable String id) {
        Map<String, Object> apt = appointmentService.getById(id);
        ApiResponseUtil.assertPatientOwnsRecord(jdbc, AuthUser.fromRequest(req),
                apt.get(ApiResponseUtil.KEY_PATIENT_ID), "Access denied to another patient's appointment");
        return ApiResponseUtil.ok(apt);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> create(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        AuthUser user = AuthUser.fromRequest(req);
        Map<String, Object> payload = ApiResponseUtil.scopeBodyToPatient(jdbc, user, body);
        return ResponseEntity.status(201).body(ApiResponseUtil.ok("Appointment booked successfully", appointmentService.create(payload, user)));
    }

    @PutMapping("/{id}/status")
    @RequireRole({"admin", "doctor", "staff"})
    public Map<String, Object> updateStatus(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        String status = HelperUtil.str(body, "status", "");
        return ApiResponseUtil.ok("Appointment status updated to " + status,
                appointmentService.updateStatus(id, status, body, AuthUser.fromRequest(req)));
    }

    @PutMapping("/{id}/reschedule")
    public Map<String, Object> reschedule(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        AuthUser user = AuthUser.fromRequest(req);
        Map<String, Object> apt = appointmentService.getById(id);
        ApiResponseUtil.assertPatientOwnsRecord(jdbc, user,
                apt.get(ApiResponseUtil.KEY_PATIENT_ID), "Access denied: Cannot reschedule another patient's appointment");
        return ApiResponseUtil.ok("Appointment rescheduled successfully", appointmentService.reschedule(id, body, user));
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> cancel(HttpServletRequest req, @PathVariable String id, @RequestBody(required = false) Map<String, Object> body) {
        AuthUser user = AuthUser.fromRequest(req);
        Map<String, Object> apt = appointmentService.getById(id);
        ApiResponseUtil.assertPatientOwnsRecord(jdbc, user,
                apt.get(ApiResponseUtil.KEY_PATIENT_ID), "Access denied: Cannot cancel another patient's appointment");
        String reason = body != null ? HelperUtil.str(body, "reason", "") : "";
        return ApiResponseUtil.ok("Appointment cancelled", appointmentService.cancel(id, reason, user));
    }
}
