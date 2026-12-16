package com.hospital.management.controller;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import com.hospital.management.security.RequireRole;
import com.hospital.management.service.BillingService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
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
        Map<String, String> filters = new LinkedHashMap<>(params);
        AuthUser user = AuthUser.fromRequest(req);
        if (user != null && "patient".equals(user.role())) {
            List<Map<String, Object>> pats = jdbc.queryForList("SELECT id FROM patients WHERE user_id = ? OR LOWER(email) = LOWER(?)", user.id(), user.email());
            if (!pats.isEmpty()) {
                filters.put("patient_id", String.valueOf(pats.get(0).get("id")));
            }
        }
        List<Map<String, Object>> list = billingService.getAllInvoices(filters);
        return Map.of("success", true, "count", list.size(), "data", list);
    }

    @GetMapping("/patient-accounts")
    public Map<String, Object> getPatientAccounts(HttpServletRequest req, @RequestParam Map<String, String> params) {
        Map<String, String> filters = new LinkedHashMap<>(params);
        AuthUser user = AuthUser.fromRequest(req);
        if (user != null && "patient".equals(user.role())) {
            List<Map<String, Object>> pats = jdbc.queryForList("SELECT id FROM patients WHERE user_id = ? OR LOWER(email) = LOWER(?)", user.id(), user.email());
            if (!pats.isEmpty()) {
                filters.put("patient_id", String.valueOf(pats.get(0).get("id")));
            }
        }
        List<Map<String, Object>> list = billingService.getPatientBillingAccounts(filters);
        return Map.of("success", true, "count", list.size(), "data", list);
    }

    @GetMapping("/invoices/{id}")
    public Map<String, Object> getInvoiceById(HttpServletRequest req, @PathVariable String id) {
        Map<String, Object> invoice = billingService.getInvoiceById(id);
        AuthUser user = AuthUser.fromRequest(req);
        if (user != null && "patient".equals(user.role())) {
            List<Map<String, Object>> pats = jdbc.queryForList("SELECT id FROM patients WHERE user_id = ? OR LOWER(email) = LOWER(?)", user.id(), user.email());
            if (pats.isEmpty() || !String.valueOf(pats.get(0).get("id")).equals(invoice.get("patient_id"))) {
                throw new ApiException(403, "Access denied: You may only view your own bills");
            }
        }
        return Map.of("success", true, "data", invoice);
    }

    @GetMapping("/invoices/{id}/receipt")
    public Map<String, Object> getReceipt(@PathVariable String id) {
        return Map.of("success", true, "data", billingService.getReceipt(id));
    }

    @PostMapping("/invoices")
    @RequireRole({"admin", "accountant", "staff"})
    public ResponseEntity<Map<String, Object>> createInvoice(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(Map.of("success", true, "message", "Invoice generated successfully", "data", billingService.createInvoice(body, AuthUser.fromRequest(req))));
    }

    @PostMapping("/invoices/{id}/payments")
    @RequireRole({"admin", "accountant", "staff", "patient"})
    public Map<String, Object> recordPayment(HttpServletRequest req, @PathVariable String id, @RequestBody Map<String, Object> body) {
        AuthUser user = AuthUser.fromRequest(req);
        if (user != null && "patient".equals(user.role())) {
            Map<String, Object> invoice = billingService.getInvoiceById(id);
            List<Map<String, Object>> pats = jdbc.queryForList("SELECT id FROM patients WHERE user_id = ? OR LOWER(email) = LOWER(?)", user.id(), user.email());
            if (pats.isEmpty() || !String.valueOf(pats.get(0).get("id")).equals(invoice.get("patient_id"))) {
                throw new ApiException(403, "Access denied: You may only pay your own invoices");
            }
        }
        return Map.of("success", true, "message", "Payment recorded successfully", "data", billingService.recordPayment(id, body, user));
    }

    @GetMapping("/payments")
    public Map<String, Object> getAllPayments(HttpServletRequest req, @RequestParam Map<String, String> params) {
        Map<String, String> filters = new LinkedHashMap<>(params);
        AuthUser user = AuthUser.fromRequest(req);
        if (user != null && "patient".equals(user.role())) {
            List<Map<String, Object>> pats = jdbc.queryForList("SELECT id FROM patients WHERE user_id = ? OR LOWER(email) = LOWER(?)", user.id(), user.email());
            if (!pats.isEmpty()) {
                filters.put("patient_id", String.valueOf(pats.get(0).get("id")));
            }
        }
        List<Map<String, Object>> list = billingService.getAllPayments(filters);
        return Map.of("success", true, "count", list.size(), "data", list);
    }

    @GetMapping("/payment-methods")
    public Map<String, Object> getPaymentMethods(HttpServletRequest req) {
        List<Map<String, Object>> list = billingService.getPaymentMethods(AuthUser.fromRequest(req));
        return Map.of("success", true, "count", list.size(), "data", list);
    }

    @PostMapping("/payment-methods")
    public ResponseEntity<Map<String, Object>> addPaymentMethod(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(Map.of("success", true, "message", "Payment method saved", "data", billingService.addPaymentMethod(body, AuthUser.fromRequest(req))));
    }

    @PutMapping("/payment-methods/{id}/default")
    public Map<String, Object> setDefaultPaymentMethod(HttpServletRequest req, @PathVariable String id) {
        return Map.of("success", true, "message", "Default payment method updated", "data", billingService.setDefaultPaymentMethod(id, AuthUser.fromRequest(req)));
    }

    @DeleteMapping("/payment-methods/{id}")
    public Map<String, Object> deletePaymentMethod(HttpServletRequest req, @PathVariable String id) {
        return billingService.deletePaymentMethod(id, AuthUser.fromRequest(req));
    }

    @GetMapping("/summary")
    @RequireRole({"admin", "accountant"})
    public Map<String, Object> getSummary() {
        return Map.of("success", true, "data", billingService.getSummary());
    }
}
