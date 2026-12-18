package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class BillingService {

    private static final String KEY_PATIENT_ID = "patient_id";
    private static final String KEY_SEARCH = "search";
    private static final String NOT_FOUND_SUFFIX = "' not found";
    private static final String ROLE_PATIENT = "patient";
    private static final String MODULE_BILLING = "billing";
    private static final String KEY_PAYMENT_METHOD = "payment_method";
    private static final String METHOD_CREDIT_CARD = "credit_card";
    private static final String METHOD_NET_BANKING = "net_banking";
    private static final String METHOD_BANK_TRANSFER = "bank_transfer";
    private static final String SQL_PM_BY_ID = "SELECT * FROM payment_methods WHERE id = ?";
    private static final String KEY_USER_ID = "user_id";
    private static final String KEY_INSURANCE_PROVIDER = "insurance_provider";
    private static final String KEY_TOTAL_INVOICED = "total_invoiced";
    private static final String KEY_QTY = "quantity";
    private static final String KEY_UNIT_PRICE = "unit_price";
    private static final String KEY_DESCRIPTION = "description";
    private static final String KEY_ITEM_TYPE = "item_type";

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public BillingService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public List<Map<String, Object>> getAllInvoices(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM invoices WHERE 1=1");
        List<Object> params = new ArrayList<>();

        HelperUtil.addEq(sql, params, KEY_PATIENT_ID, filters.get(KEY_PATIENT_ID));
        HelperUtil.addEq(sql, params, "status", filters.get("status"));
        if (!HelperUtil.isBlank(filters.get("from_date"))) {
            sql.append(" AND issue_date >= ?");
            params.add(filters.get("from_date"));
        }
        if (!HelperUtil.isBlank(filters.get("to_date"))) {
            sql.append(" AND issue_date <= ?");
            params.add(filters.get("to_date"));
        }
        HelperUtil.addSearch(sql, params, filters.get(KEY_SEARCH), "id", "patient_name");

        sql.append(" ORDER BY issue_date DESC, created_at DESC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getInvoiceById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM invoices WHERE id = ?", id);
        if (list.isEmpty()) {
            throw new ApiException(404, "Invoice with ID '" + id + NOT_FOUND_SUFFIX);
        }
        Map<String, Object> invoice = new LinkedHashMap<>(list.get(0));
        List<Map<String, Object>> items = jdbc.queryForList("SELECT * FROM invoice_items WHERE invoice_id = ?", id);
        List<Map<String, Object>> payments = jdbc.queryForList("SELECT * FROM payments WHERE invoice_id = ? ORDER BY payment_date DESC", id);
        List<Map<String, Object>> pats = jdbc.queryForList(
                "SELECT id, name, phone, email, address, insurance_provider, insurance_policy_number FROM patients WHERE id = ?",
                invoice.get(KEY_PATIENT_ID)
        );

        invoice.put("items", items);
        invoice.put("payments", payments);
        invoice.put(ROLE_PATIENT, pats.isEmpty() ? null : pats.get(0));
        return invoice;
    }

    public Map<String, Object> createRegistrationInvoice(String patientId) {
        if (HelperUtil.isBlank(patientId)) return Map.of();
        List<Map<String, Object>> pats = jdbc.queryForList("SELECT * FROM patients WHERE id = ?", patientId);
        if (pats.isEmpty()) return Map.of();
        Map<String, Object> patient = pats.get(0);

        List<Map<String, Object>> existing = jdbc.queryForList(
                "SELECT id FROM invoices WHERE patient_id = ? AND notes LIKE '%Registration%'", patientId);
        if (!existing.isEmpty()) {
            return getInvoiceById(String.valueOf(existing.get(0).get("id")));
        }

        double fee = 50.0;
        double taxAmount = HelperUtil.round2(fee * 0.05);
        double totalAmount = HelperUtil.round2(fee + taxAmount);
        String invId = HelperUtil.generateId("INV");
        String today = HelperUtil.todayUtc();
        String now = HelperUtil.nowUtc();

        String notes = buildRegistrationNotes(
                HelperUtil.str(patient, KEY_INSURANCE_PROVIDER, "").trim(),
                HelperUtil.str(patient, "insurance_policy_number", "").trim()
        );

        jdbc.update("""
                INSERT INTO invoices (id, patient_id, patient_name, appointment_id, issue_date, due_date, subtotal, tax_amount, discount_amount, total_amount, paid_amount, status, notes, created_at)
                VALUES (?, ?, ?, NULL, ?, ?, ?, ?, 0.0, ?, 0.0, 'unpaid', ?, ?)
                """, invId, patient.get("id"), patient.get("name"), today, today, fee, taxAmount, totalAmount, notes, now);

        jdbc.update("""
                INSERT INTO invoice_items (id, invoice_id, description, item_type, quantity, unit_price, total_price)
                VALUES (?, ?, 'Hospital Registration & Medical Records Opening', 'registration', 1, ?, ?)
                """, HelperUtil.generateId("ITM"), invId, fee, fee);

        audit.log("SYSTEM", "Hospital Billing System", "system", "REGISTRATION_INVOICE_GENERATED", MODULE_BILLING,
                "Initial registration invoice " + invId + " ($" + totalAmount + ") generated for patient " + patient.get("name") + " (" + patient.get("id") + ")", "127.0.0.1");

        return getInvoiceById(invId);
    }

    public void createAppointmentCompletionInvoice(String appointmentId, String patientId, String patientName, String doctorId, String doctorName) {
        List<Map<String, Object>> existing = jdbc.queryForList("SELECT id FROM invoices WHERE appointment_id = ?", appointmentId);
        if (!existing.isEmpty()) return;

        List<Map<String, Object>> docs = jdbc.queryForList("SELECT consultation_fee FROM doctors WHERE id = ?", doctorId);
        double fee = docs.isEmpty() ? 50.0 : HelperUtil.toDouble(docs.get(0).get("consultation_fee"), 50.0);
        double taxAmount = HelperUtil.round2(fee * 0.05);
        double totalAmount = HelperUtil.round2(fee + taxAmount);

        String invId = HelperUtil.generateId("INV");
        String today = HelperUtil.todayUtc();
        String now = HelperUtil.nowUtc();

        jdbc.update("""
                INSERT INTO invoices (id, patient_id, patient_name, appointment_id, issue_date, due_date, subtotal, tax_amount, discount_amount, total_amount, paid_amount, status, notes, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 0.0, ?, 0.0, 'unpaid', ?, ?)
                """, invId, patientId, patientName, appointmentId, today, today, fee, taxAmount, totalAmount,
                "Generated automatically upon completion of consultation with " + doctorName, now);

        jdbc.update("""
                INSERT INTO invoice_items (id, invoice_id, description, item_type, quantity, unit_price, total_price)
                VALUES (?, ?, ?, 'consultation', 1, ?, ?)
                """, HelperUtil.generateId("ITM"), invId, "Consultation with " + doctorName, fee, fee);
    }

    public List<Map<String, Object>> getPatientBillingAccounts(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("""
                SELECT
                  p.id as patient_id,
                  p.name as patient_name,
                  p.phone,
                  p.email,
                  p.gender,
                  p.date_of_birth,
                  p.blood_group,
                  p.insurance_provider,
                  p.insurance_policy_number,
                  p.status as patient_status,
                  p.created_at as registered_at,
                  COALESCE(SUM(i.total_amount), 0.0) as total_invoiced,
                  COALESCE(SUM(i.paid_amount), 0.0) as total_paid,
                  COALESCE(SUM(CASE WHEN i.status != 'paid' THEN (i.total_amount - i.paid_amount) ELSE 0 END), 0.0) as total_due,
                  COUNT(i.id) as invoice_count,
                  MAX(i.issue_date) as last_invoice_date
                FROM patients p
                LEFT JOIN invoices i ON p.id = i.patient_id
                WHERE 1=1
                """);
        List<Object> params = new ArrayList<>();

        HelperUtil.addEq(sql, params, "p.id", filters.get(KEY_PATIENT_ID));
        HelperUtil.addSearch(sql, params, filters.get(KEY_SEARCH), "p.id", "p.name", "p.phone", "p.insurance_provider", "p.insurance_policy_number");
        if (!HelperUtil.isBlank(filters.get(KEY_INSURANCE_PROVIDER))) {
            sql.append(" AND LOWER(COALESCE(p.insurance_provider,'')) LIKE LOWER(?)");
            params.add("%" + filters.get(KEY_INSURANCE_PROVIDER) + "%");
        }

        sql.append(" GROUP BY p.id, p.name, p.phone, p.email, p.gender, p.date_of_birth, p.blood_group, p.insurance_provider, p.insurance_policy_number, p.status, p.created_at ORDER BY p.created_at DESC");

        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), params.toArray());
        List<Map<String, Object>> result = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            Map<String, Object> row = new LinkedHashMap<>(r);
            double inv = HelperUtil.round2(HelperUtil.toDouble(r.get(KEY_TOTAL_INVOICED), 0.0));
            double paid = HelperUtil.round2(HelperUtil.toDouble(r.get("total_paid"), 0.0));
            double due = HelperUtil.round2(HelperUtil.toDouble(r.get("total_due"), 0.0));
            row.put(KEY_TOTAL_INVOICED, inv);
            row.put("total_paid", paid);
            row.put("total_due", due);
            row.put("claim_status", resolveClaimStatus(HelperUtil.str(r, KEY_INSURANCE_PROVIDER, "").trim(), due));
            result.add(row);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> createInvoice(Map<String, Object> data, AuthUser user) {
        String patientId = HelperUtil.strOrNull(data, KEY_PATIENT_ID);
        if (HelperUtil.isBlank(patientId)) throw new ApiException("Patient ID is required");

        List<Map<String, Object>> pats = jdbc.queryForList("SELECT id, name FROM patients WHERE id = ?", patientId);
        if (pats.isEmpty()) throw new ApiException(404, "Patient '" + patientId + NOT_FOUND_SUFFIX);
        Map<String, Object> patient = pats.get(0);

        Object rawItems = data.get("items");
        if (!(rawItems instanceof List<?> itemList) || itemList.isEmpty()) {
            throw new ApiException("Invoice must include at least one billable item");
        }

        double subtotal = 0.0;
        List<Map<String, Object>> processedItems = new ArrayList<>();
        for (Object obj : itemList) {
            Map<String, Object> item = (Map<String, Object>) obj;
            int qty = Math.max(1, HelperUtil.toInt(item.get(KEY_QTY), 1));
            double unitPrice = HelperUtil.toDouble(item.get(KEY_UNIT_PRICE), 0.0);
            double totalPrice = qty * unitPrice;
            subtotal += totalPrice;

            Map<String, Object> pItem = new LinkedHashMap<>();
            pItem.put("id", HelperUtil.generateId("ITM"));
            pItem.put(KEY_DESCRIPTION, HelperUtil.str(item, KEY_DESCRIPTION, "Medical Service"));
            pItem.put(KEY_ITEM_TYPE, HelperUtil.str(item, KEY_ITEM_TYPE, "procedure"));
            pItem.put(KEY_QTY, qty);
            pItem.put(KEY_UNIT_PRICE, unitPrice);
            pItem.put("total_price", totalPrice);
            processedItems.add(pItem);
        }

        double parsedDiscount = HelperUtil.toDouble(data.get("discount_amount"), 0.0);
        double taxableAmount = Math.max(0.0, subtotal - parsedDiscount);
        double taxAmount = HelperUtil.round2(taxableAmount * 0.05);
        double totalAmount = HelperUtil.round2(taxableAmount + taxAmount);

        String invoiceId = HelperUtil.generateId("INV");
        String issueDate = HelperUtil.str(data, "issue_date", HelperUtil.todayUtc());
        String dueDate = HelperUtil.str(data, "due_date", HelperUtil.todayUtc());
        String appointmentId = HelperUtil.strOrNull(data, "appointment_id");
        String notes = HelperUtil.str(data, "notes", "");

        jdbc.update("""
                INSERT INTO invoices (id, patient_id, patient_name, appointment_id, issue_date, due_date, subtotal, tax_amount, discount_amount, total_amount, paid_amount, status, notes, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0.0, 'unpaid', ?, ?)
                """, invoiceId, patient.get("id"), patient.get("name"), appointmentId, issueDate, dueDate, subtotal, taxAmount, parsedDiscount, totalAmount, notes, HelperUtil.nowUtc());

        for (Map<String, Object> pItem : processedItems) {
            jdbc.update("""
                    INSERT INTO invoice_items (id, invoice_id, description, item_type, quantity, unit_price, total_price)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, pItem.get("id"), invoiceId, pItem.get(KEY_DESCRIPTION), pItem.get(KEY_ITEM_TYPE), pItem.get(KEY_QTY), pItem.get(KEY_UNIT_PRICE), pItem.get("total_price"));
        }

        audit.log(user, "INVOICE_CREATED", MODULE_BILLING, "Invoice " + invoiceId + " generated for " + patient.get("name") + " totaling $" + totalAmount);
        return getInvoiceById(invoiceId);
    }

    public Map<String, Object> recordPayment(String invoiceId, Map<String, Object> data, AuthUser user) {
        double parsedAmount = HelperUtil.toDouble(data.get("amount"), 0.0);
        if (parsedAmount <= 0) {
            throw new ApiException("Valid payment amount greater than zero is required");
        }

        List<Map<String, Object>> invs = jdbc.queryForList("SELECT * FROM invoices WHERE id = ?", invoiceId);
        if (invs.isEmpty()) throw new ApiException(404, "Invoice '" + invoiceId + NOT_FOUND_SUFFIX);
        Map<String, Object> invoice = invs.get(0);

        double totalAmount = HelperUtil.toDouble(invoice.get("total_amount"), 0.0);
        double paidAmount = HelperUtil.toDouble(invoice.get("paid_amount"), 0.0);
        double remainingDue = HelperUtil.round2(totalAmount - paidAmount);

        if (remainingDue <= 0) {
            throw new ApiException("This invoice has already been paid in full");
        }
        if (parsedAmount > remainingDue + 0.01) {
            throw new ApiException("Payment amount ($" + parsedAmount + ") exceeds remaining balance of $" + remainingDue);
        }

        double newPaidAmount = HelperUtil.round2(paidAmount + parsedAmount);
        String newStatus = newPaidAmount >= totalAmount - 0.01 ? "paid" : "partially_paid";

        String paymentId = HelperUtil.generateId("PAY");
        String paymentMethod = HelperUtil.str(data, KEY_PAYMENT_METHOD, METHOD_CREDIT_CARD).trim().toLowerCase();
        String refNum = resolveReferenceNumber(paymentMethod, HelperUtil.str(data, "reference_number", "").trim());
        String notes = HelperUtil.str(data, "notes", "");
        String now = HelperUtil.nowUtc();

        jdbc.update("""
                INSERT INTO payments (id, invoice_id, amount, payment_method, reference_number, notes, payment_date, processed_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, paymentId, invoiceId, parsedAmount, paymentMethod, refNum, notes, now, user != null ? user.name() : "System", now);

        jdbc.update("UPDATE invoices SET paid_amount = ?, status = ? WHERE id = ?", newPaidAmount, newStatus, invoiceId);

        audit.log(user, "PAYMENT_RECORDED", MODULE_BILLING, "Payment of $" + parsedAmount + " received for " + invoiceId + " via " + paymentMethod + " (" + refNum + ")");
        return getInvoiceById(invoiceId);
    }

    public List<Map<String, Object>> getAllPayments(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("""
                SELECT p.*, i.patient_id, i.patient_name, i.total_amount as invoice_total, i.status as invoice_status
                FROM payments p
                JOIN invoices i ON p.invoice_id = i.id
                WHERE 1=1
                """);
        List<Object> params = new ArrayList<>();

        HelperUtil.addEq(sql, params, "i.patient_id", filters.get(KEY_PATIENT_ID));
        if (!HelperUtil.isBlank(filters.get(KEY_PAYMENT_METHOD))) {
            sql.append(" AND LOWER(p.payment_method) = LOWER(?)");
            params.add(filters.get(KEY_PAYMENT_METHOD));
        }
        HelperUtil.addSearch(sql, params, filters.get(KEY_SEARCH), "p.id", "p.invoice_id", "i.patient_name", "p.reference_number");

        sql.append(" ORDER BY p.payment_date DESC, p.created_at DESC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public List<Map<String, Object>> getPaymentMethods(AuthUser user) {
        if (user != null && ROLE_PATIENT.equals(user.role())) {
            return jdbc.queryForList(
                    "SELECT * FROM payment_methods WHERE user_id = ? AND status = 'active' ORDER BY is_default DESC, created_at DESC",
                    user.id()
            );
        }
        return jdbc.queryForList("SELECT * FROM payment_methods WHERE status = 'active' ORDER BY is_default DESC, created_at DESC");
    }

    public Map<String, Object> addPaymentMethod(Map<String, Object> data, AuthUser user) {
        String methodType = HelperUtil.str(data, "method_type", "").trim().toLowerCase();
        String provider = HelperUtil.str(data, "provider", "").trim();
        String rawAccount = HelperUtil.str(data, "account_number", HelperUtil.str(data, "masked_account", "")).trim();
        String expiry = HelperUtil.strOrNull(data, "expiry");
        boolean makeDefault = isTruthyFlag(data.get("is_default"));

        if (HelperUtil.isBlank(methodType) || HelperUtil.isBlank(rawAccount)) {
            throw new ApiException("Payment method type and account/card/UPI details are required");
        }

        String masked = maskPaymentAccount(methodType, rawAccount);
        String label = HelperUtil.str(data, "label", "").trim();
        if (HelperUtil.isBlank(label)) {
            label = defaultPaymentLabel(methodType, provider, masked);
        }

        String userId = user != null ? user.id() : null;
        if (makeDefault && userId != null) {
            jdbc.update("UPDATE payment_methods SET is_default = 0 WHERE user_id = ?", userId);
        }

        String id = HelperUtil.generateId("PM");
        jdbc.update("""
                INSERT INTO payment_methods (id, user_id, method_type, label, provider, masked_account, expiry, is_default, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'active', ?)
                """, id, userId, methodType, label, provider, masked, expiry, makeDefault ? 1 : 0, HelperUtil.nowUtc());

        audit.log(user, "PAYMENT_METHOD_ADDED", MODULE_BILLING, "Added payment method " + label + " (" + methodType + ")");
        return jdbc.queryForMap(SQL_PM_BY_ID, id);
    }

    public Map<String, Object> setDefaultPaymentMethod(String id, AuthUser user) {
        Map<String, Object> pm = requireOwnedPaymentMethod(id, user);
        if (pm.get(KEY_USER_ID) != null) {
            jdbc.update("UPDATE payment_methods SET is_default = 0 WHERE user_id = ?", pm.get(KEY_USER_ID));
        }
        jdbc.update("UPDATE payment_methods SET is_default = 1 WHERE id = ?", id);
        return jdbc.queryForMap(SQL_PM_BY_ID, id);
    }

    public Map<String, Object> deletePaymentMethod(String id, AuthUser user) {
        Map<String, Object> pm = requireOwnedPaymentMethod(id, user);
        jdbc.update("DELETE FROM payment_methods WHERE id = ?", id);
        audit.log(user, "PAYMENT_METHOD_REMOVED", MODULE_BILLING, "Removed payment method " + pm.get("label") + " (" + id + ")");
        return Map.of("success", true, "message", "Payment method removed");
    }

    private Map<String, Object> requireOwnedPaymentMethod(String id, AuthUser user) {
        List<Map<String, Object>> list = jdbc.queryForList(SQL_PM_BY_ID, id);
        if (list.isEmpty()) throw new ApiException(404, "Payment method '" + id + NOT_FOUND_SUFFIX);
        Map<String, Object> pm = list.get(0);
        if (user != null && ROLE_PATIENT.equals(user.role()) && !user.id().equals(pm.get(KEY_USER_ID))) {
            throw new ApiException(403, "Access denied");
        }
        return pm;
    }

    private static String buildRegistrationNotes(String insProv, String insPol) {
        if (insProv.isEmpty()) {
            return "Hospital Registration & Clinical Intake Fee - Self-Pay Account";
        }
        String policySuffix = insPol.isEmpty() ? "" : " (Policy #" + insPol + ")";
        return "Hospital Registration & Clinical Intake Fee - Pending Claim via " + insProv + policySuffix;
    }

    private static String resolveClaimStatus(String insProvider, double due) {
        if (!insProvider.isEmpty()) {
            return due > 0 ? "Claim Pending Verification" : "Claim Settled / Cleared";
        }
        return due > 0 ? "Self-Pay Due" : "Account Settled";
    }

    private static String resolveReferenceNumber(String paymentMethod, String provided) {
        if (!provided.isEmpty()) {
            return provided;
        }
        String prefix = switch (paymentMethod) {
            case "upi" -> "UPI";
            case "insurance" -> "CLM";
            case METHOD_NET_BANKING, METHOD_BANK_TRANSFER -> "NEFT";
            case "wallet" -> "WLT";
            case "cash" -> "CASH";
            default -> "TXN";
        };
        return HelperUtil.generateId(prefix);
    }

    private static boolean isTruthyFlag(Object value) {
        return Boolean.TRUE.equals(value) || "1".equals(String.valueOf(value));
    }

    private static String defaultPaymentLabel(String methodType, String provider, String masked) {
        return switch (methodType) {
            case METHOD_CREDIT_CARD -> formatSpaceLabel(provider, "Credit Card", masked);
            case "debit_card" -> formatSpaceLabel(provider, "Debit Card", masked);
            case "upi" -> formatParenLabel(provider, "UPI", masked);
            case METHOD_NET_BANKING, METHOD_BANK_TRANSFER -> formatSpaceLabel(provider, "Bank Account", masked);
            case "insurance" -> formatParenLabel(provider, "Insurance Policy", masked);
            case "wallet" -> formatParenLabel(provider, "Digital Wallet", masked);
            default -> methodType;
        };
    }

    private static String formatSpaceLabel(String provider, String fallback, String masked) {
        return (provider.isEmpty() ? fallback : provider) + " " + masked;
    }

    private static String formatParenLabel(String provider, String fallback, String masked) {
        return (provider.isEmpty() ? fallback : provider) + " (" + masked + ")";
    }

    private String maskPaymentAccount(String type, String raw) {
        if (METHOD_CREDIT_CARD.equals(type) || "debit_card".equals(type)) {
            String digits = raw.replaceAll("\\D", "");
            if (digits.length() >= 4) {
                return "**** **** **** " + digits.substring(digits.length() - 4);
            }
        } else if (METHOD_NET_BANKING.equals(type) || METHOD_BANK_TRANSFER.equals(type)) {
            String digits = raw.replaceAll("\\s+", "");
            if (digits.length() >= 4 && !digits.startsWith("*")) {
                return "**** " + digits.substring(digits.length() - 4);
            }
        }
        return raw;
    }

    public Map<String, Object> getSummary() {
        Map<String, Object> totals = jdbc.queryForMap("""
                SELECT
                  COALESCE(SUM(total_amount), 0.0) as total_invoiced,
                  COALESCE(SUM(paid_amount), 0.0) as total_collected,
                  COALESCE(SUM(CASE WHEN status != 'paid' THEN (total_amount - paid_amount) ELSE 0 END), 0.0) as total_outstanding,
                  COUNT(*) as total_invoices
                FROM invoices
                """);

        List<Map<String, Object>> statusCounts = jdbc.queryForList("""
                SELECT status, COUNT(*) as count, COALESCE(SUM(total_amount), 0.0) as sum_amount
                FROM invoices
                GROUP BY status
                """);

        String todayPrefix = HelperUtil.todayUtc() + "%";
        Map<String, Object> todayPayments = jdbc.queryForMap("""
                SELECT COALESCE(SUM(amount), 0.0) as today_collections, COUNT(*) as today_transactions
                FROM payments
                WHERE payment_date LIKE ?
                """, todayPrefix);

        Map<String, Object> financials = new LinkedHashMap<>();
        financials.put(KEY_TOTAL_INVOICED, HelperUtil.toDouble(totals.get(KEY_TOTAL_INVOICED), 0.0));
        financials.put("total_collected", HelperUtil.toDouble(totals.get("total_collected"), 0.0));
        financials.put("total_outstanding", HelperUtil.toDouble(totals.get("total_outstanding"), 0.0));
        financials.put("today_collections", HelperUtil.toDouble(todayPayments.get("today_collections"), 0.0));

        Map<String, Object> counts = new LinkedHashMap<>();
        counts.put("total_invoices", HelperUtil.toLong(totals.get("total_invoices"), 0L));
        counts.put("today_transactions", HelperUtil.toLong(todayPayments.get("today_transactions"), 0L));
        counts.put("by_status", statusCounts);

        return Map.of("financials", financials, "counts", counts);
    }

    public Map<String, Object> getReceipt(String invoiceId) {
        Map<String, Object> inv = getInvoiceById(invoiceId);
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT \"key\", \"value\" FROM hospital_settings");
        Map<String, String> settingsMap = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            settingsMap.put(String.valueOf(r.get("key")), String.valueOf(r.get("value")));
        }

        Map<String, Object> hospital = new LinkedHashMap<>();
        hospital.put("name", settingsMap.getOrDefault("hospital_name", "Metropolitan General Hospital"));
        hospital.put("address", settingsMap.getOrDefault("hospital_address", "742 Healthcare Boulevard"));
        hospital.put("phone", settingsMap.getOrDefault("hospital_phone", "+1 (555) 234-5678"));
        hospital.put("email", settingsMap.getOrDefault("hospital_email", "billing@metrogeneral.org"));
        hospital.put("tax_rate", settingsMap.getOrDefault("tax_rate_percent", "5.0%"));

        return Map.of("hospital", hospital, "invoice", inv);
    }
}
