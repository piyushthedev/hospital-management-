package com.hospital.management.controller;

import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.AppointmentService;
import com.hospital.management.service.HelperUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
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
        Map<String, String> filters = new LinkedHashMap<>(params);
        AuthUser user = AuthUser.fromRequest(req);
        if (user != null && "patient".equals(user.role())) {
            List<Map<String, Object>> pats = jdbc.queryForList("SELECT id FROM patients WHERE user_id = ? OR LOWER(email) = LOWER(?)", user.id(), user.email());
            if (!pats.isEmpty()) {
                filters.put("patient_id", String.valueOf(pats.get(0).get("id")));
            }
        }
        List<Map<String, Object>> list = appointmentService.getAll(filters);
        return Map.of("success", true, "count", list.size(), "data", list);
    }

    @GetMapping("/{id}")
    public Map<String, Object> getById(@PathVariable String id) {
        return Map.of("success", true, "data", appointmentService.getById(id));
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> create(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        AuthUser user = AuthUser.fromRequest(req);
        Map<String, Object> payload = new LinkedHashMap<>(body);
        if (user != null && "patient".equals(user.role())) {
            List<Map<String, Object>> pats = jdbc.queryForList("SELECT id FROM patients WHERE user_id = ? OR LOWER(email) = LOWER(?)", user.id(), user.email());
            if (!pats.isEmpty()) {
                payload.put("patient_id", String.valueOf(pats.get(0).get("id")));
            }
        }
        return ResponseEntity.status(201).body(Map.of("success", true, "message", "Appointment booked successfully", "data", appointmentService.create(payload, user)));
    }

    @PutMapping("/{id}/status")
    @RequireRole({"admin", "doctor", "staff"})
    public Map<String, Object> updateStatus(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        String status = HelperUtil.str(body, "status", "");
        return Map.of("success", true, "message", "Appointment status updated to " + status,
                "data", appointmentService.updateStatus(id, status, body, AuthUser.fromRequest(req)));
    }

    @PutMapping("/{id}/reschedule")
    public Map<String, Object> reschedule(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        return Map.of("success", true, "message", "Appointment rescheduled successfully", "data", appointmentService.reschedule(id, body, AuthUser.fromRequest(req)));
    }

    @DeleteMapping("/{id}")
    public Map<String, Object> cancel(HttpServletRequest req, @PathVariable String id, @RequestBody(required = false) Map<String, Object> body) {
        String reason = body != null ? HelperUtil.str(body, "reason", "") : "";
        return Map.of("success", true, "message", "Appointment cancelled", "data", appointmentService.cancel(id, reason, AuthUser.fromRequest(req)));
    }
}
