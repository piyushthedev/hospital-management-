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

    private final JdbcTemplate jdbc;
    private final AuditService audit;

    public BillingService(JdbcTemplate jdbc, AuditService audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    public List<Map<String, Object>> getAllInvoices(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("SELECT * FROM invoices WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (!HelperUtil.isBlank(filters.get("patient_id"))) {
            sql.append(" AND patient_id = ?");
            params.add(filters.get("patient_id"));
        }
        if (!HelperUtil.isBlank(filters.get("status"))) {
            sql.append(" AND status = ?");
            params.add(filters.get("status"));
        }
        if (!HelperUtil.isBlank(filters.get("from_date"))) {
            sql.append(" AND issue_date >= ?");
            params.add(filters.get("from_date"));
        }
        if (!HelperUtil.isBlank(filters.get("to_date"))) {
            sql.append(" AND issue_date <= ?");
            params.add(filters.get("to_date"));
        }
        if (!HelperUtil.isBlank(filters.get("search"))) {
            sql.append(" AND (LOWER(id) LIKE LOWER(?) OR LOWER(patient_name) LIKE LOWER(?))");
            String term = "%" + filters.get("search") + "%";
            params.add(term);
            params.add(term);
        }

        sql.append(" ORDER BY issue_date DESC, created_at DESC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getInvoiceById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM invoices WHERE id = ?", id);
        if (list.isEmpty()) {
            throw new ApiException(404, "Invoice with ID '" + id + "' not found");
        }
        Map<String, Object> invoice = new LinkedHashMap<>(list.get(0));
        List<Map<String, Object>> items = jdbc.queryForList("SELECT * FROM invoice_items WHERE invoice_id = ?", id);
        List<Map<String, Object>> payments = jdbc.queryForList("SELECT * FROM payments WHERE invoice_id = ? ORDER BY payment_date DESC", id);
        List<Map<String, Object>> pats = jdbc.queryForList(
                "SELECT id, name, phone, email, address, insurance_provider, insurance_policy_number FROM patients WHERE id = ?",
                invoice.get("patient_id")
        );

        invoice.put("items", items);
        invoice.put("payments", payments);
        invoice.put("patient", pats.isEmpty() ? null : pats.get(0));
        return invoice;
    }

    public Map<String, Object> createRegistrationInvoice(String patientId) {
        if (HelperUtil.isBlank(patientId)) return null;
        List<Map<String, Object>> pats = jdbc.queryForList("SELECT * FROM patients WHERE id = ?", patientId);
        if (pats.isEmpty()) return null;
        Map<String, Object> patient = pats.get(0);

        List<Map<String, Object>> existing = jdbc.queryForList(
                "SELECT id FROM invoices WHERE patient_id = ? AND notes LIKE '%Registration%'", patientId);
        if (!existing.isEmpty()) {
            return getInvoiceById(String.valueOf(existing.get(0).get("id")));
        }

        double fee = 50.0;
        double taxAmount = Math.round((fee * 0.05) * 100.0) / 100.0;
        double totalAmount = Math.round((fee + taxAmount) * 100.0) / 100.0;
        String invId = HelperUtil.generateId("INV");
        String today = HelperUtil.todayUtc();
        String now = HelperUtil.nowUtc();

        String insProv = HelperUtil.str(patient, "insurance_provider", "").trim();
        String insPol = HelperUtil.str(patient, "insurance_policy_number", "").trim();
        String notes = !insProv.isEmpty()
                ? "Hospital Registration & Clinical Intake Fee - Pending Claim via " + insProv + (!insPol.isEmpty() ? " (Policy #" + insPol + ")" : "")
                : "Hospital Registration & Clinical Intake Fee - Self-Pay Account";

        jdbc.update("""
                INSERT INTO invoices (id, patient_id, patient_name, appointment_id, issue_date, due_date, subtotal, tax_amount, discount_amount, total_amount, paid_amount, status, notes, created_at)
                VALUES (?, ?, ?, NULL, ?, ?, ?, ?, 0.0, ?, 0.0, 'unpaid', ?, ?)
                """, invId, patient.get("id"), patient.get("name"), today, today, fee, taxAmount, totalAmount, notes, now);

        jdbc.update("""
                INSERT INTO invoice_items (id, invoice_id, description, item_type, quantity, unit_price, total_price)
                VALUES (?, ?, 'Hospital Registration & Medical Records Opening', 'registration', 1, ?, ?)
                """, HelperUtil.generateId("ITM"), invId, fee, fee);

        audit.log("SYSTEM", "Hospital Billing System", "system", "REGISTRATION_INVOICE_GENERATED", "billing",
                "Initial registration invoice " + invId + " ($" + totalAmount + ") generated for patient " + patient.get("name") + " (" + patient.get("id") + ")", "127.0.0.1");

        return getInvoiceById(invId);
    }

    public void createAppointmentCompletionInvoice(String appointmentId, String patientId, String patientName, String doctorId, String doctorName) {
        List<Map<String, Object>> existing = jdbc.queryForList("SELECT id FROM invoices WHERE appointment_id = ?", appointmentId);
        if (!existing.isEmpty()) return;

        List<Map<String, Object>> docs = jdbc.queryForList("SELECT consultation_fee FROM doctors WHERE id = ?", doctorId);
        double fee = docs.isEmpty() ? 50.0 : HelperUtil.toDouble(docs.get(0).get("consultation_fee"), 50.0);
        double taxAmount = Math.round((fee * 0.05) * 100.0) / 100.0;
        double totalAmount = Math.round((fee + taxAmount) * 100.0) / 100.0;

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

        if (!HelperUtil.isBlank(filters.get("patient_id"))) {
            sql.append(" AND p.id = ?");
            params.add(filters.get("patient_id"));
        }
        if (!HelperUtil.isBlank(filters.get("search"))) {
            sql.append(" AND (LOWER(p.id) LIKE LOWER(?) OR LOWER(p.name) LIKE LOWER(?) OR LOWER(p.phone) LIKE LOWER(?) OR LOWER(COALESCE(p.insurance_provider,'')) LIKE LOWER(?) OR LOWER(COALESCE(p.insurance_policy_number,'')) LIKE LOWER(?))");
            String term = "%" + filters.get("search") + "%";
            params.add(term); params.add(term); params.add(term); params.add(term); params.add(term);
        }
        if (!HelperUtil.isBlank(filters.get("insurance_provider"))) {
            sql.append(" AND LOWER(COALESCE(p.insurance_provider,'')) LIKE LOWER(?)");
            params.add("%" + filters.get("insurance_provider") + "%");
        }

        sql.append(" GROUP BY p.id, p.name, p.phone, p.email, p.gender, p.date_of_birth, p.blood_group, p.insurance_provider, p.insurance_policy_number, p.status, p.created_at ORDER BY p.created_at DESC");

        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), params.toArray());
        List<Map<String, Object>> result = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            Map<String, Object> row = new LinkedHashMap<>(r);
            double inv = Math.round(HelperUtil.toDouble(r.get("total_invoiced"), 0.0) * 100.0) / 100.0;
            double paid = Math.round(HelperUtil.toDouble(r.get("total_paid"), 0.0) * 100.0) / 100.0;
            double due = Math.round(HelperUtil.toDouble(r.get("total_due"), 0.0) * 100.0) / 100.0;
            row.put("total_invoiced", inv);
            row.put("total_paid", paid);
            row.put("total_due", due);
            String ins = HelperUtil.str(r, "insurance_provider", "").trim();
            String claimStatus = !ins.isEmpty()
                    ? (due > 0 ? "Claim Pending Verification" : "Claim Settled / Cleared")
                    : (due > 0 ? "Self-Pay Due" : "Account Settled");
            row.put("claim_status", claimStatus);
            result.add(row);
        }
        return result;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> createInvoice(Map<String, Object> data, AuthUser user) {
        String patientId = HelperUtil.strOrNull(data, "patient_id");
        if (HelperUtil.isBlank(patientId)) throw new ApiException("Patient ID is required");

        List<Map<String, Object>> pats = jdbc.queryForList("SELECT id, name FROM patients WHERE id = ?", patientId);
        if (pats.isEmpty()) throw new ApiException(404, "Patient '" + patientId + "' not found");
        Map<String, Object> patient = pats.get(0);

        Object rawItems = data.get("items");
        if (!(rawItems instanceof List<?> itemList) || itemList.isEmpty()) {
            throw new ApiException("Invoice must include at least one billable item");
        }

        double subtotal = 0.0;
        List<Map<String, Object>> processedItems = new ArrayList<>();
        for (Object obj : itemList) {
            Map<String, Object> item = (Map<String, Object>) obj;
            int qty = HelperUtil.toInt(item.get("quantity"), 1);
            if (qty <= 0) qty = 1;
            double unitPrice = HelperUtil.toDouble(item.get("unit_price"), 0.0);
            double totalPrice = qty * unitPrice;
            subtotal += totalPrice;

            Map<String, Object> pItem = new LinkedHashMap<>();
            pItem.put("id", HelperUtil.generateId("ITM"));
            pItem.put("description", HelperUtil.str(item, "description", "Medical Service"));
            pItem.put("item_type", HelperUtil.str(item, "item_type", "procedure"));
            pItem.put("quantity", qty);
            pItem.put("unit_price", unitPrice);
            pItem.put("total_price", totalPrice);
            processedItems.add(pItem);
        }

        double parsedDiscount = HelperUtil.toDouble(data.get("discount_amount"), 0.0);
        double taxableAmount = Math.max(0.0, subtotal - parsedDiscount);
        double taxAmount = Math.round((taxableAmount * 0.05) * 100.0) / 100.0;
        double totalAmount = Math.round((taxableAmount + taxAmount) * 100.0) / 100.0;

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
                    """, pItem.get("id"), invoiceId, pItem.get("description"), pItem.get("item_type"), pItem.get("quantity"), pItem.get("unit_price"), pItem.get("total_price"));
        }

        audit.log(user, "INVOICE_CREATED", "billing", "Invoice " + invoiceId + " generated for " + patient.get("name") + " totaling $" + totalAmount);
        return getInvoiceById(invoiceId);
    }

    public Map<String, Object> recordPayment(String invoiceId, Map<String, Object> data, AuthUser user) {
        double parsedAmount = HelperUtil.toDouble(data.get("amount"), 0.0);
        if (parsedAmount <= 0) {
            throw new ApiException("Valid payment amount greater than zero is required");
        }

        List<Map<String, Object>> invs = jdbc.queryForList("SELECT * FROM invoices WHERE id = ?", invoiceId);
        if (invs.isEmpty()) throw new ApiException(404, "Invoice '" + invoiceId + "' not found");
        Map<String, Object> invoice = invs.get(0);

        double totalAmount = HelperUtil.toDouble(invoice.get("total_amount"), 0.0);
        double paidAmount = HelperUtil.toDouble(invoice.get("paid_amount"), 0.0);
        double remainingDue = Math.round((totalAmount - paidAmount) * 100.0) / 100.0;

        if (remainingDue <= 0) {
            throw new ApiException("This invoice has already been paid in full");
        }
        if (parsedAmount > remainingDue + 0.01) {
            throw new ApiException("Payment amount ($" + parsedAmount + ") exceeds remaining balance of $" + remainingDue);
        }

        double newPaidAmount = Math.round((paidAmount + parsedAmount) * 100.0) / 100.0;
        boolean isFullyPaid = newPaidAmount >= totalAmount - 0.01;
        String newStatus = isFullyPaid ? "paid" : "partially_paid";

        String paymentId = HelperUtil.generateId("PAY");
        String paymentMethod = HelperUtil.str(data, "payment_method", "credit_card").trim().toLowerCase();
        String refNum = HelperUtil.str(data, "reference_number", "").trim();
        if (refNum.isEmpty()) {
            String prefix = switch (paymentMethod) {
                case "upi" -> "UPI";
                case "insurance" -> "CLM";
                case "net_banking", "bank_transfer" -> "NEFT";
                case "wallet" -> "WLT";
                case "cash" -> "CASH";
                default -> "TXN";
            };
            refNum = HelperUtil.generateId(prefix);
        }
        String notes = HelperUtil.str(data, "notes", "");
        String now = HelperUtil.nowUtc();

        jdbc.update("""
                INSERT INTO payments (id, invoice_id, amount, payment_method, reference_number, notes, payment_date, processed_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, paymentId, invoiceId, parsedAmount, paymentMethod, refNum, notes, now, user != null ? user.name() : "System", now);

        jdbc.update("UPDATE invoices SET paid_amount = ?, status = ? WHERE id = ?", newPaidAmount, newStatus, invoiceId);

        audit.log(user, "PAYMENT_RECORDED", "billing", "Payment of $" + parsedAmount + " received for " + invoiceId + " via " + paymentMethod + " (" + refNum + ")");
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

        if (!HelperUtil.isBlank(filters.get("patient_id"))) {
            sql.append(" AND i.patient_id = ?");
            params.add(filters.get("patient_id"));
        }
        if (!HelperUtil.isBlank(filters.get("payment_method"))) {
            sql.append(" AND LOWER(p.payment_method) = LOWER(?)");
            params.add(filters.get("payment_method"));
        }
        if (!HelperUtil.isBlank(filters.get("search"))) {
            sql.append(" AND (LOWER(p.id) LIKE LOWER(?) OR LOWER(p.invoice_id) LIKE LOWER(?) OR LOWER(i.patient_name) LIKE LOWER(?) OR LOWER(COALESCE(p.reference_number,'')) LIKE LOWER(?))");
            String term = "%" + filters.get("search") + "%";
            params.add(term); params.add(term); params.add(term); params.add(term);
        }

        sql.append(" ORDER BY p.payment_date DESC, p.created_at DESC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public List<Map<String, Object>> getPaymentMethods(AuthUser user) {
        if (user != null && "patient".equals(user.role())) {
            return jdbc.queryForList(
                    "SELECT * FROM payment_methods WHERE user_id = ? AND status = 'active' ORDER BY is_default DESC, created_at DESC",
                    user.id()
            );
        }
        return jdbc.queryForList("SELECT * FROM payment_methods WHERE status = 'active' ORDER BY is_default DESC, created_at DESC");
    }

    public Map<String, Object> addPaymentMethod(Map<String, Object> data, AuthUser user) {
        String methodType = HelperUtil.str(data, "method_type", "").trim().toLowerCase();
        String label = HelperUtil.str(data, "label", "").trim();
        String provider = HelperUtil.str(data, "provider", "").trim();
        String rawAccount = HelperUtil.str(data, "account_number", HelperUtil.str(data, "masked_account", "")).trim();
        String expiry = HelperUtil.strOrNull(data, "expiry");
        boolean makeDefault = Boolean.TRUE.equals(data.get("is_default")) || "1".equals(String.valueOf(data.get("is_default")));

        if (HelperUtil.isBlank(methodType) || HelperUtil.isBlank(rawAccount)) {
            throw new ApiException("Payment method type and account/card/UPI details are required");
        }

        String masked = maskPaymentAccount(methodType, rawAccount);
        if (HelperUtil.isBlank(label)) {
            label = switch (methodType) {
                case "credit_card" -> (provider.isEmpty() ? "Credit Card" : provider) + " " + masked;
                case "debit_card" -> (provider.isEmpty() ? "Debit Card" : provider) + " " + masked;
                case "upi" -> (provider.isEmpty() ? "UPI" : provider) + " (" + masked + ")";
                case "net_banking", "bank_transfer" -> (provider.isEmpty() ? "Bank Account" : provider) + " " + masked;
                case "insurance" -> (provider.isEmpty() ? "Insurance Policy" : provider) + " (" + masked + ")";
                case "wallet" -> (provider.isEmpty() ? "Digital Wallet" : provider) + " (" + masked + ")";
                default -> methodType;
            };
        }

        String userId = user != null ? user.id() : null;
        if (makeDefault && userId != null) {
            jdbc.update("UPDATE payment_methods SET is_default = 0 WHERE user_id = ?", userId);
        }

        String id = HelperUtil.generateId("PM");
        String now = HelperUtil.nowUtc();
        jdbc.update("""
                INSERT INTO payment_methods (id, user_id, method_type, label, provider, masked_account, expiry, is_default, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'active', ?)
                """, id, userId, methodType, label, provider, masked, expiry, makeDefault ? 1 : 0, now);

        audit.log(user, "PAYMENT_METHOD_ADDED", "billing", "Added payment method " + label + " (" + methodType + ")");
        return jdbc.queryForMap("SELECT * FROM payment_methods WHERE id = ?", id);
    }

    public Map<String, Object> setDefaultPaymentMethod(String id, AuthUser user) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM payment_methods WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Payment method '" + id + "' not found");
        Map<String, Object> pm = list.get(0);
        if (user != null && "patient".equals(user.role()) && !user.id().equals(pm.get("user_id"))) {
            throw new ApiException(403, "Access denied");
        }
        if (pm.get("user_id") != null) {
            jdbc.update("UPDATE payment_methods SET is_default = 0 WHERE user_id = ?", pm.get("user_id"));
        }
        jdbc.update("UPDATE payment_methods SET is_default = 1 WHERE id = ?", id);
        return jdbc.queryForMap("SELECT * FROM payment_methods WHERE id = ?", id);
    }

    public Map<String, Object> deletePaymentMethod(String id, AuthUser user) {
        List<Map<String, Object>> list = jdbc.queryForList("SELECT * FROM payment_methods WHERE id = ?", id);
        if (list.isEmpty()) throw new ApiException(404, "Payment method '" + id + "' not found");
        Map<String, Object> pm = list.get(0);
        if (user != null && "patient".equals(user.role()) && !user.id().equals(pm.get("user_id"))) {
            throw new ApiException(403, "Access denied");
        }
        jdbc.update("DELETE FROM payment_methods WHERE id = ?", id);
        audit.log(user, "PAYMENT_METHOD_REMOVED", "billing", "Removed payment method " + pm.get("label") + " (" + id + ")");
        return Map.of("success", true, "message", "Payment method removed");
    }

    private String maskPaymentAccount(String type, String raw) {
        if ("credit_card".equals(type) || "debit_card".equals(type)) {
            String digits = raw.replaceAll("[^0-9]", "");
            if (digits.length() >= 4) {
                return "**** **** **** " + digits.substring(digits.length() - 4);
            }
        } else if ("net_banking".equals(type) || "bank_transfer".equals(type)) {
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
        financials.put("total_invoiced", HelperUtil.toDouble(totals.get("total_invoiced"), 0.0));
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
