package com.hospital.management.controller;

import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.PatientPortalService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/patient-portal")
@RequireRole({"patient"})
public class PatientPortalController {

    private final PatientPortalService portalService;

    public PatientPortalController(PatientPortalService portalService) {
        this.portalService = portalService;
    }

    @GetMapping("/dashboard")
    public Map<String, Object> getDashboard(HttpServletRequest req) {
        return ApiResponseUtil.ok(portalService.getDashboard(AuthUser.fromRequest(req)));
    }

    @GetMapping("/doctors")
    public Map<String, Object> getDoctors(@RequestParam Map<String, String> params) {
        return ApiResponseUtil.okList(portalService.getPublicDoctors(params));
    }

    @GetMapping("/doctors/{id}/slots")
    public Map<String, Object> getDoctorSlots(@PathVariable String id, @RequestParam(required = false) String date) {
        return ApiResponseUtil.ok(portalService.getDoctorSlots(id, date));
    }

    @GetMapping("/appointments")
    public Map<String, Object> getAppointments(HttpServletRequest req) {
        String patientId = portalService.requireLinkedPatientId(AuthUser.fromRequest(req));
        return ApiResponseUtil.okList(portalService.getAppointments(patientId));
    }

    @GetMapping("/records")
    public Map<String, Object> getRecords(
            HttpServletRequest req,
            @RequestParam(value = "from_date", required = false) String fromDate,
            @RequestParam(value = "to_date", required = false) String toDate
    ) {
        String patientId = portalService.requireLinkedPatientId(AuthUser.fromRequest(req));
        return ApiResponseUtil.ok(portalService.getRecords(patientId, fromDate, toDate));
    }

    @GetMapping("/prescriptions")
    public Map<String, Object> getPrescriptions(HttpServletRequest req) {
        String patientId = portalService.requireLinkedPatientId(AuthUser.fromRequest(req));
        return ApiResponseUtil.okList(portalService.getPrescriptions(patientId));
    }

    @GetMapping("/lab-reports")
    public Map<String, Object> getLabReports(HttpServletRequest req) {
        String patientId = portalService.requireLinkedPatientId(AuthUser.fromRequest(req));
        return ApiResponseUtil.okList(portalService.getLabReports(patientId));
    }

    @GetMapping("/admissions")
    public Map<String, Object> getAdmissions(HttpServletRequest req) {
        String patientId = portalService.requireLinkedPatientId(AuthUser.fromRequest(req));
        return ApiResponseUtil.okList(portalService.getAdmissions(patientId));
    }

    @GetMapping("/billing")
    public Map<String, Object> getBilling(HttpServletRequest req) {
        String patientId = portalService.requireLinkedPatientId(AuthUser.fromRequest(req));
        return ApiResponseUtil.ok(portalService.getBillingOverview(patientId));
    }

    @GetMapping("/notifications")
    public Map<String, Object> getNotifications(HttpServletRequest req) {
        return ApiResponseUtil.okList(portalService.getNotifications(AuthUser.fromRequest(req)));
    }

    @PutMapping("/notifications/{id}/read")
    public Map<String, Object> markRead(HttpServletRequest req, @PathVariable String id) {
        return ApiResponseUtil.ok(portalService.markNotificationRead(id, AuthUser.fromRequest(req)));
    }

    @PutMapping("/notifications/read-all")
    public Map<String, Object> markAllRead(HttpServletRequest req) {
        return ApiResponseUtil.ok(portalService.markAllNotificationsRead(AuthUser.fromRequest(req)));
    }

    @GetMapping("/support")
    public Map<String, Object> getSupport(HttpServletRequest req) {
        return ApiResponseUtil.ok(portalService.getSupportOverview(AuthUser.fromRequest(req)));
    }

    @PostMapping("/complaints")
    public ResponseEntity<Map<String, Object>> submitComplaint(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(ApiResponseUtil.ok(
                "Support request submitted successfully",
                portalService.submitComplaint(body, AuthUser.fromRequest(req))
        ));
    }

    @GetMapping("/preferences")
    public Map<String, Object> getPreferences(HttpServletRequest req) {
        return ApiResponseUtil.ok(portalService.getPreferences(AuthUser.fromRequest(req)));
    }

    @PutMapping("/preferences")
    public Map<String, Object> updatePreferences(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ApiResponseUtil.ok("Preferences updated", portalService.updatePreferences(body, AuthUser.fromRequest(req)));
    }

    @PutMapping("/contact")
    public Map<String, Object> updateContact(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ApiResponseUtil.ok("Contact information updated", portalService.updateSelfContact(body, AuthUser.fromRequest(req)));
    }
}
