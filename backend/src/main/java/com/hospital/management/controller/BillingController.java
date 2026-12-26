package com.hospital.management.controller;

import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.BillingService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/billing")
public class BillingController {

    private final BillingService billingService;
    private final JdbcTemplate jdbc;

    public BillingController(BillingService billingService, JdbcTemplate jdbc) {
        this.billingService = billingService;
        this.jdbc = jdbc;
    }

    @GetMapping("/invoices")
    public Map<String, Object> getAllInvoices(HttpServletRequest req, @RequestParam Map<String, String> params) {
        Map<String, String> filters = ApiResponseUtil.scopeFiltersToPatient(jdbc, AuthUser.fromRequest(req), params);
        return ApiResponseUtil.okList(billingService.getAllInvoices(filters));
    }

    @GetMapping("/patient-accounts")
    public Map<String, Object> getPatientAccounts(HttpServletRequest req, @RequestParam Map<String, String> params) {
        Map<String, String> filters = ApiResponseUtil.scopeFiltersToPatient(jdbc, AuthUser.fromRequest(req), params);
        return ApiResponseUtil.okList(billingService.getPatientBillingAccounts(filters));
    }

    @GetMapping("/invoices/{id}")
    public Map<String, Object> getInvoiceById(HttpServletRequest req, @PathVariable String id) {
        Map<String, Object> invoice = billingService.getInvoiceById(id);
        ApiResponseUtil.assertPatientOwnsRecord(jdbc, AuthUser.fromRequest(req), invoice.get(ApiResponseUtil.KEY_PATIENT_ID), "Access denied: You may only view your own bills");
        return ApiResponseUtil.ok(invoice);
    }

    @GetMapping("/invoices/{id}/receipt")
    public Map<String, Object> getReceipt(HttpServletRequest req, @PathVariable String id) {
        Map<String, Object> invoice = billingService.getInvoiceById(id);
        ApiResponseUtil.assertPatientOwnsRecord(jdbc, AuthUser.fromRequest(req),
                invoice.get(ApiResponseUtil.KEY_PATIENT_ID), "Access denied: You may only view your own receipts");
        return ApiResponseUtil.ok(billingService.getReceipt(id));
    }

    @PostMapping("/invoices")
    @RequireRole({"admin", "accountant", "staff"})
    public ResponseEntity<Map<String, Object>> createInvoice(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(ApiResponseUtil.ok("Invoice generated successfully", billingService.createInvoice(body, AuthUser.fromRequest(req))));
    }

    @PostMapping("/invoices/{id}/payments")
    @RequireRole({"admin", "accountant", "staff", "patient"})
    public Map<String, Object> recordPayment(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        AuthUser user = AuthUser.fromRequest(req);
        if (user != null && ApiResponseUtil.ROLE_PATIENT.equals(user.role())) {
            Map<String, Object> invoice = billingService.getInvoiceById(id);
            ApiResponseUtil.assertPatientOwnsRecord(jdbc, user, invoice.get(ApiResponseUtil.KEY_PATIENT_ID), "Access denied: You may only pay your own invoices");
        }
        return ApiResponseUtil.ok("Payment recorded successfully", billingService.recordPayment(id, body, user));
    }

    @GetMapping("/payments")
    public Map<String, Object> getAllPayments(HttpServletRequest req, @RequestParam Map<String, String> params) {
        Map<String, String> filters = ApiResponseUtil.scopeFiltersToPatient(jdbc, AuthUser.fromRequest(req), params);
        return ApiResponseUtil.okList(billingService.getAllPayments(filters));
    }

    @GetMapping("/payment-methods")
    public Map<String, Object> getPaymentMethods(HttpServletRequest req) {
        return ApiResponseUtil.okList(billingService.getPaymentMethods(AuthUser.fromRequest(req)));
    }

    @PostMapping("/payment-methods")
    public ResponseEntity<Map<String, Object>> addPaymentMethod(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(ApiResponseUtil.ok("Payment method saved", billingService.addPaymentMethod(body, AuthUser.fromRequest(req))));
    }

    @PutMapping("/payment-methods/{id}/default")
    public Map<String, Object> setDefaultPaymentMethod(HttpServletRequest req, @PathVariable String id) {
        return ApiResponseUtil.ok("Default payment method updated", billingService.setDefaultPaymentMethod(id, AuthUser.fromRequest(req)));
    }

    @DeleteMapping("/payment-methods/{id}")
    public Map<String, Object> deletePaymentMethod(HttpServletRequest req, @PathVariable String id) {
        return billingService.deletePaymentMethod(id, AuthUser.fromRequest(req));
    }

    @GetMapping("/summary")
    @RequireRole({"admin", "accountant"})
    public Map<String, Object> getSummary() {
        return ApiResponseUtil.ok(billingService.getSummary());
    }
}
