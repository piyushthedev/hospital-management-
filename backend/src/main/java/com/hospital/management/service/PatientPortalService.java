package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Patient-scoped service backing the redesigned Patient Portal.
 * Enforces strict record ownership, redacts draft/unverified lab results,
 * omits private staff contact details from doctor discovery, and uses live DB data only.
 */
@Service
public class PatientPortalService {

    private static final String KEY_PATIENT_ID = "patient_id";
    private static final String KEY_STATUS = "status";
    private static final String KEY_IS_READ = "is_read";
    private static final String STATUS_COMPLETED = "completed";
    private static final Set<String> VALID_COMPLAINT_CATEGORIES = Set.of(
            "general", "appointment", "billing", "clinical", "feedback", "identity_change"
    );

    private final JdbcTemplate jdbc;
    private final AuditService audit;
    private final DoctorService doctorService;
    private final BillingService billingService;
    private final PharmacyService pharmacyService;

    @Value("${app.payment.gateway-configured:false}")
    private boolean paymentGatewayConfigured;

    public PatientPortalService(
            JdbcTemplate jdbc,
            AuditService audit,
            DoctorService doctorService,
            BillingService billingService,
            PharmacyService pharmacyService
    ) {
        this.jdbc = jdbc;
        this.audit = audit;
        this.doctorService = doctorService;
        this.billingService = billingService;
        this.pharmacyService = pharmacyService;
    }

    public String requireLinkedPatientId(AuthUser user) {
        if (user == null) {
            throw new ApiException(401, "Unauthorized");
        }
        List<Map<String, Object>> pats = jdbc.queryForList(
                "SELECT id FROM patients WHERE user_id = ? OR LOWER(email) = LOWER(?) LIMIT 1",
                user.id(), user.email() != null ? user.email() : ""
        );
        if (pats.isEmpty()) {
            throw new ApiException(404, "No patient profile is linked to this account yet. Please contact reception.");
        }
        return String.valueOf(pats.get(0).get("id"));
    }

    public Map<String, Object> getDashboard(AuthUser user) {
        String patientId = requireLinkedPatientId(user);
        Map<String, Object> patient = getPatientSummary(patientId);
        List<Map<String, Object>> appointments = getAppointments(patientId);
        List<Map<String, Object>> prescriptions = pharmacyService.getAllPrescriptions(Map.of(KEY_PATIENT_ID, patientId));
        List<Map<String, Object>> labReports = getLabReports(patientId);
        Map<String, Object> billing = getBillingOverview(patientId);
        List<Map<String, Object>> admissions = getAdmissions(patientId);

        syncNotifications(patientId, appointments, prescriptions, labReports, billing, admissions);
        List<Map<String, Object>> notifications = listNotifications(patientId);
        long unreadCount = notifications.stream().filter(n -> HelperUtil.toInt(n.get(KEY_IS_READ), 0) == 0).count();

        Map<String, Object> upcomingApt = appointments.stream()
                .filter(a -> Set.of("scheduled", "confirmed", "in_progress").contains(String.valueOf(a.get(KEY_STATUS))))
                .findFirst().orElse(null);

        Map<String, Object> followUpApt = appointments.stream()
                .filter(a -> "follow_up".equalsIgnoreCase(String.valueOf(a.get("type")))
                        && !Set.of("cancelled", "no_show").contains(String.valueOf(a.get(KEY_STATUS))))
                .findFirst().orElse(null);

        List<Map<String, Object>> publishedLabs = labReports.stream()
                .filter(o -> Boolean.TRUE.equals(o.get("is_published")))
                .limit(5)
                .toList();

        Map<String, Object> currentAdmission = admissions.stream()
                .filter(a -> "admitted".equals(String.valueOf(a.get(KEY_STATUS))))
                .findFirst().orElse(null);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("patient", patient);
        res.put("upcoming_appointment", upcomingApt);
        res.put("follow_up_appointment", followUpApt);
        res.put("recent_prescriptions", prescriptions.stream().limit(5).toList());
        res.put("latest_lab_reports", publishedLabs);
        res.put("billing_summary", billing.get("summary"));
        res.put("recent_notifications", notifications.stream().limit(6).toList());
        res.put("unread_notifications", unreadCount);
        res.put("current_admission", currentAdmission);
        res.put("hospital", getHospitalContactInfo());
        return res;
    }

    public Map<String, Object> getPatientSummary(String patientId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT p.id, p.first_name, p.last_name, p.name, p.date_of_birth, p.gender,
                       p.blood_group, p.phone, p.email, p.address,
                       p.emergency_contact_name, p.emergency_contact_phone,
                       p.insurance_provider, p.insurance_policy_number,
                       p.status, p.bed_id, p.allergies, p.chronic_conditions, p.created_at,
                       b.room_number, b.bed_number, b.ward_type
                FROM patients p
                LEFT JOIN beds b ON p.bed_id = b.id
                WHERE p.id = ?
                """, patientId);
        if (rows.isEmpty()) {
            throw new ApiException(404, "Patient profile not found");
        }
        return new LinkedHashMap<>(rows.get(0));
    }

    /**
     * Public-safe doctor directory excluding private email, phone, user_id, and license_number.
     */
    public List<Map<String, Object>> getPublicDoctors(Map<String, String> filters) {
        StringBuilder sql = new StringBuilder("""
                SELECT id, name, department_id, department_name, specialization,
                       qualification, experience_years, consultation_fee,
                       availability_status, schedule_days, shift_hours, room_number
                FROM doctors
                WHERE 1=1
                """);
        List<Object> params = new ArrayList<>();
        HelperUtil.addEq(sql, params, "department_id", filters.get("department_id"));
        HelperUtil.addEq(sql, params, "availability_status", filters.get("availability_status"));
        if (!HelperUtil.isBlank(filters.get("specialization"))) {
            sql.append(" AND LOWER(specialization) LIKE LOWER(?)");
            params.add("%" + filters.get("specialization").trim() + "%");
        }
        HelperUtil.addSearch(sql, params, filters.get("search"), "name", "specialization", "department_name", "qualification");
        sql.append(" ORDER BY name ASC");
        return jdbc.queryForList(sql.toString(), params.toArray());
    }

    public Map<String, Object> getDoctorSlots(String doctorId, String date) {
        String targetDate = HelperUtil.isBlank(date) ? HelperUtil.todayUtc() : date.trim();
        Map<String, Object> raw = doctorService.getSchedule(doctorId, targetDate);
        List<Map<String, Object>> safeSlots = new ArrayList<>();
        Object scheduleObj = raw.get("schedule");
        if (scheduleObj instanceof List<?> list) {
            for (Object entry : list) {
                if (entry instanceof Map<?, ?> slotMap) {
                    boolean avail = Boolean.TRUE.equals(slotMap.get("is_available"));
                    Map<String, Object> safe = new LinkedHashMap<>();
                    safe.put("time_slot", String.valueOf(slotMap.get("time_slot")));
                    safe.put("available", avail);
                    safe.put("is_available", avail);
                    safeSlots.add(safe);
                }
            }
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("doctor_id", raw.get("doctor_id"));
        out.put("doctor_name", raw.get("doctor_name"));
        out.put("date", raw.get("date"));
        out.put("slots", safeSlots);
        return out;
    }

    public List<Map<String, Object>> getAppointments(String patientId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT a.id, a.patient_id, a.patient_name, a.doctor_id, a.doctor_name,
                       a.department_id, a.department_name, a.appointment_date, a.time_slot,
                       a.reason, a.type, a.status, a.notes, a.created_at, a.updated_at,
                       d.consultation_fee
                FROM appointments a
                LEFT JOIN doctors d ON a.doctor_id = d.id
                WHERE a.patient_id = ?
                ORDER BY a.appointment_date DESC, a.time_slot ASC
                """, patientId);

        List<Map<String, Object>> out = new ArrayList<>(rows.size());
        for (Map<String, Object> row : rows) {
            Map<String, Object> apt = new LinkedHashMap<>(row);
            String aptDate = String.valueOf(row.get("appointment_date"));
            String doctorId = String.valueOf(row.get("doctor_id"));
            String timeSlot = String.valueOf(row.get("time_slot"));
            Long rank = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM appointments
                    WHERE doctor_id = ? AND appointment_date = ? AND status NOT IN ('cancelled', 'no_show')
                      AND (time_slot < ? OR (time_slot = ? AND id <= ?))
                    """, Long.class, doctorId, aptDate, timeSlot, timeSlot, row.get("id"));
            String status = String.valueOf(row.get(KEY_STATUS));
            boolean active = !Set.of("cancelled", "no_show").contains(status);
            apt.put("queue_token", active && rank != null && rank > 0 ? String.format("T-%02d", rank) : null);
            apt.put("check_in_status", switch (status) {
                case "in_progress" -> "In Consultation";
                case "completed" -> "Completed";
                case "confirmed" -> "Confirmed — Ready for Check-In";
                case "cancelled" -> "Cancelled";
                case "no_show" -> "Missed";
                default -> "Scheduled";
            });
            out.add(apt);
        }
        return out;
    }

    public Map<String, Object> getRecords(String patientId, String fromDate, String toDate) {
        Map<String, Object> patient = getPatientSummary(patientId);
        StringBuilder sql = new StringBuilder("""
                SELECT id, patient_id, doctor_id, doctor_name, appointment_id,
                       record_type, diagnosis, prescription, symptoms, vitals, notes, created_at
                FROM medical_records
                WHERE patient_id = ? AND record_type <> 'lab_result'
                """);
        List<Object> params = new ArrayList<>();
        params.add(patientId);
        if (!HelperUtil.isBlank(fromDate)) {
            sql.append(" AND created_at >= ?");
            params.add(fromDate.trim());
        }
        if (!HelperUtil.isBlank(toDate)) {
            sql.append(" AND created_at <= ?");
            params.add(toDate.trim() + " 23:59:59");
        }
        sql.append(" ORDER BY created_at DESC");

        List<Map<String, Object>> consultations = jdbc.queryForList(sql.toString(), params.toArray());
        List<Map<String, Object>> admissions = getAdmissions(patientId);

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("patient", patient);
        res.put("allergies", patient.get("allergies"));
        res.put("chronic_conditions", patient.get("chronic_conditions"));
        res.put("blood_group", patient.get("blood_group"));
        res.put("consultations", consultations);
        res.put("discharge_summaries", admissions.stream().filter(a -> "discharged".equals(String.valueOf(a.get(KEY_STATUS)))).toList());
        return res;
    }

    public List<Map<String, Object>> getPrescriptions(String patientId) {
        return pharmacyService.getAllPrescriptions(Map.of(KEY_PATIENT_ID, patientId));
    }

    /**
     * Returns patient lab orders while strictly redacting draft/unverified results
     * until status == 'completed' (verified & published).
     */
    public List<Map<String, Object>> getLabReports(String patientId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT o.id, o.patient_id, o.patient_name, o.doctor_id, o.doctor_name,
                       o.test_id, o.test_name, o.status, o.normal_range, o.scheduled_date,
                       o.time_slot, o.collection_type, o.ordered_at, o.completed_at,
                       o.sample_collected_at, o.pathologist_name,
                       o.result_value, o.report_payload, o.report_interpretation,
                       o.report_file_name, o.report_content_type, o.report_file_size,
                       o.report_uploaded_at, o.notes,
                       t.code AS test_code, t.category AS test_category, t.sample_type
                FROM lab_orders o
                LEFT JOIN lab_tests t ON t.id = o.test_id
                WHERE o.patient_id = ?
                ORDER BY o.ordered_at DESC
                """, patientId);

        List<Map<String, Object>> out = new ArrayList<>(rows.size());
        for (Map<String, Object> raw : rows) {
            Map<String, Object> row = new LinkedHashMap<>(raw);
            boolean published = STATUS_COMPLETED.equals(String.valueOf(raw.get(KEY_STATUS)));
            row.put("is_published", published);
            row.put("is_radiology", isRadiologyOrder(raw));
            if (!published) {
                row.put("result_value", null);
                row.put("report_payload", null);
                row.put("report_interpretation", null);
                row.put("report_file_name", null);
                row.put("report_content_type", null);
                row.put("report_file_size", null);
                row.put("notes", null);
            }
            out.add(row);
        }
        return out;
    }

    public List<Map<String, Object>> getAdmissions(String patientId) {
        return jdbc.queryForList("""
                SELECT a.id, a.patient_id, a.bed_id, a.admission_date, a.discharge_date,
                       a.reason, a.doctor_id, a.status, a.notes, a.created_at,
                       b.room_number, b.bed_number, b.ward_type, b.daily_rate,
                       d.name AS doctor_name
                FROM patient_admissions a
                LEFT JOIN beds b ON a.bed_id = b.id
                LEFT JOIN doctors d ON a.doctor_id = d.id
                WHERE a.patient_id = ?
                ORDER BY a.admission_date DESC
                """, patientId);
    }

    public Map<String, Object> getBillingOverview(String patientId) {
        List<Map<String, Object>> invoices = billingService.getAllInvoices(Map.of(KEY_PATIENT_ID, patientId));
        List<Map<String, Object>> enrichedInvoices = new ArrayList<>(invoices.size());
        Map<String, Double> categoryTotals = new LinkedHashMap<>();
        categoryTotals.put("consultation", 0.0);
        categoryTotals.put("laboratory", 0.0);
        categoryTotals.put("pharmacy", 0.0);
        categoryTotals.put("radiology", 0.0);
        categoryTotals.put("room_charge", 0.0);
        categoryTotals.put("other", 0.0);

        double totalInvoiced = 0.0;
        double totalPaid = 0.0;
        for (Map<String, Object> inv : invoices) {
            String invId = String.valueOf(inv.get("id"));
            List<Map<String, Object>> items = jdbc.queryForList("SELECT * FROM invoice_items WHERE invoice_id = ?", invId);
            Map<String, Object> fullInv = new LinkedHashMap<>(inv);
            fullInv.put("items", items);
            enrichedInvoices.add(fullInv);

            totalInvoiced = HelperUtil.round2(totalInvoiced + HelperUtil.toDouble(inv.get("total_amount"), 0.0));
            totalPaid = HelperUtil.round2(totalPaid + HelperUtil.toDouble(inv.get("paid_amount"), 0.0));
            for (Map<String, Object> it : items) {
                String t = String.valueOf(it.get("item_type")).toLowerCase();
                String key = categoryTotals.containsKey(t) ? t : "other";
                double val = HelperUtil.toDouble(it.get("total_price"), 0.0);
                categoryTotals.put(key, HelperUtil.round2(categoryTotals.get(key) + val));
            }
        }

        double totalDue = Math.max(0.0, HelperUtil.round2(totalInvoiced - totalPaid));
        List<Map<String, Object>> payments = billingService.getAllPayments(Map.of(KEY_PATIENT_ID, patientId));
        Map<String, Object> patient = getPatientSummary(patientId);
        String insProvider = HelperUtil.str(patient, "insurance_provider", "").trim();
        String claimStatus = insProvider.isEmpty()
                ? "Self-Pay"
                : (totalDue > 0 ? "Claim Pending Verification" : "Claim Settled");

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total_invoiced", totalInvoiced);
        summary.put("total_paid", totalPaid);
        summary.put("total_due", totalDue);
        summary.put("invoice_count", invoices.size());
        summary.put("insurance_provider", insProvider.isEmpty() ? null : insProvider);
        summary.put("insurance_policy_number", patient.get("insurance_policy_number"));
        summary.put("claim_status", claimStatus);
        summary.put("by_category", categoryTotals);
        summary.put("gateway_configured", paymentGatewayConfigured);

        return Map.of(
                "summary", summary,
                "invoices", enrichedInvoices,
                "payments", payments,
                "hospital", getHospitalContactInfo()
        );
    }

    public List<Map<String, Object>> getNotifications(AuthUser user) {
        String patientId = requireLinkedPatientId(user);
        syncNotifications(
                patientId,
                getAppointments(patientId),
                getPrescriptions(patientId),
                getLabReports(patientId),
                getBillingOverview(patientId),
                getAdmissions(patientId)
        );
        return listNotifications(patientId);
    }

    public Map<String, Object> markNotificationRead(String notificationId, AuthUser user) {
        String patientId = requireLinkedPatientId(user);
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM patient_notifications WHERE id = ?", notificationId);
        if (rows.isEmpty()) {
            throw new ApiException(404, "Notification not found");
        }
        if (!patientId.equals(String.valueOf(rows.get(0).get(KEY_PATIENT_ID)))) {
            throw new ApiException(403, "Access denied to another patient's notification");
        }
        jdbc.update("UPDATE patient_notifications SET is_read = 1 WHERE id = ?", notificationId);
        return jdbc.queryForMap("SELECT * FROM patient_notifications WHERE id = ?", notificationId);
    }

    public Map<String, Object> markAllNotificationsRead(AuthUser user) {
        String patientId = requireLinkedPatientId(user);
        int updated = jdbc.update("UPDATE patient_notifications SET is_read = 1 WHERE patient_id = ? AND is_read = 0", patientId);
        return Map.of("success", true, "updated", updated);
    }

    public Map<String, Object> getSupportOverview(AuthUser user) {
        String patientId = requireLinkedPatientId(user);
        List<Map<String, Object>> complaints = jdbc.queryForList(
                "SELECT * FROM patient_complaints WHERE patient_id = ? ORDER BY created_at DESC", patientId);
        return Map.of(
                "hospital", getHospitalContactInfo(),
                "faqs", buildFaqs(),
                "complaints", complaints
        );
    }

    public Map<String, Object> submitComplaint(Map<String, Object> data, AuthUser user) {
        String patientId = requireLinkedPatientId(user);
        String category = HelperUtil.str(data, "category", "general").trim().toLowerCase();
        if (!VALID_COMPLAINT_CATEGORIES.contains(category)) {
            throw new ApiException("Invalid request category");
        }
        String subject = HelperUtil.str(data, "subject", "").trim();
        String description = HelperUtil.str(data, "description", "").trim();
        if (HelperUtil.isBlank(subject) || HelperUtil.isBlank(description)) {
            throw new ApiException("Subject and description are required");
        }
        String id = HelperUtil.generateId("CMP");
        String now = HelperUtil.nowUtc();
        jdbc.update("""
                INSERT INTO patient_complaints (id, patient_id, category, subject, description, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'open', ?, ?)
                """, id, patientId, category, subject, description, now, now);
        audit.log(user, "PATIENT_SUPPORT_SUBMITTED", "patients", "Support request " + id + " (" + category + ") submitted");
        return jdbc.queryForMap("SELECT * FROM patient_complaints WHERE id = ?", id);
    }

    public Map<String, Object> getPreferences(AuthUser user) {
        String patientId = requireLinkedPatientId(user);
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM patient_preferences WHERE patient_id = ?", patientId);
        if (!rows.isEmpty()) {
            return rows.get(0);
        }
        Map<String, Object> defaults = new LinkedHashMap<>();
        defaults.put(KEY_PATIENT_ID, patientId);
        defaults.put("email_notifications", 1);
        defaults.put("sms_notifications", 1);
        defaults.put("appointment_reminders", 1);
        defaults.put("report_alerts", 1);
        defaults.put("share_records_research", 0);
        defaults.put("consent_telemedicine", 1);
        return defaults;
    }

    public Map<String, Object> updatePreferences(Map<String, Object> data, AuthUser user) {
        String patientId = requireLinkedPatientId(user);
        Map<String, Object> current = getPreferences(user);
        int emailN = toFlag(data, current, "email_notifications");
        int smsN = toFlag(data, current, "sms_notifications");
        int aptR = toFlag(data, current, "appointment_reminders");
        int repA = toFlag(data, current, "report_alerts");
        int share = toFlag(data, current, "share_records_research");
        int tele = toFlag(data, current, "consent_telemedicine");
        String now = HelperUtil.nowUtc();

        jdbc.update("DELETE FROM patient_preferences WHERE patient_id = ?", patientId);
        jdbc.update("""
                INSERT INTO patient_preferences (patient_id, email_notifications, sms_notifications, appointment_reminders, report_alerts, share_records_research, consent_telemedicine, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, patientId, emailN, smsN, aptR, repA, share, tele, now);
        audit.log(user, "PATIENT_PREFERENCES_UPDATED", "patients", "Updated notification & privacy preferences for " + patientId);
        return getPreferences(user);
    }

    /**
     * Updates patient-reported contact & insurance details only.
     * Clinically verified fields (blood_group, allergies, chronic_conditions) and
     * identity fields (date_of_birth, gender, name) are protected from self-edit.
     */
    public Map<String, Object> updateSelfContact(Map<String, Object> data, AuthUser user) {
        String patientId = requireLinkedPatientId(user);
        Map<String, Object> existing = getPatientSummary(patientId);
        String phone = nonBlankOr(data, existing, "phone");
        String address = data.containsKey("address") && data.get("address") != null ? String.valueOf(data.get("address")).trim() : HelperUtil.str(existing, "address", "");
        String ecName = data.containsKey("emergency_contact_name") && data.get("emergency_contact_name") != null ? String.valueOf(data.get("emergency_contact_name")).trim() : HelperUtil.str(existing, "emergency_contact_name", "");
        String ecPhone = data.containsKey("emergency_contact_phone") && data.get("emergency_contact_phone") != null ? String.valueOf(data.get("emergency_contact_phone")).trim() : HelperUtil.str(existing, "emergency_contact_phone", "");
        String insProv = data.containsKey("insurance_provider") && data.get("insurance_provider") != null ? String.valueOf(data.get("insurance_provider")).trim() : HelperUtil.str(existing, "insurance_provider", "");
        String insPol = data.containsKey("insurance_policy_number") && data.get("insurance_policy_number") != null ? String.valueOf(data.get("insurance_policy_number")).trim() : HelperUtil.str(existing, "insurance_policy_number", "");

        jdbc.update("""
                UPDATE patients
                SET phone = ?, address = ?, emergency_contact_name = ?, emergency_contact_phone = ?,
                    insurance_provider = ?, insurance_policy_number = ?
                WHERE id = ?
                """, phone, address, ecName, ecPhone, insProv, insPol, patientId);

        jdbc.update("UPDATE users SET phone = ?, updated_at = ? WHERE id = ?", phone, HelperUtil.nowUtc(), user.id());
        audit.log(user, "PATIENT_CONTACT_UPDATED", "patients", "Patient updated self-reported contact/insurance info for " + patientId);
        return getPatientSummary(patientId);
    }

    public Map<String, Object> getHospitalContactInfo() {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT \"key\", \"value\" FROM hospital_settings");
        Map<String, String> settings = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            settings.put(String.valueOf(r.get("key")), String.valueOf(r.get("value")));
        }
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("name", settings.getOrDefault("hospital_name", "Metropolitan General Hospital"));
        info.put("phone", settings.getOrDefault("hospital_phone", ""));
        info.put("email", settings.getOrDefault("hospital_email", ""));
        info.put("address", settings.getOrDefault("hospital_address", ""));
        info.put("visitor_hours", settings.getOrDefault("visitor_hours", ""));
        info.put("emergency_hotline", settings.getOrDefault("emergency_hotline", ""));
        return info;
    }

    @SuppressWarnings("unchecked")
    private void syncNotifications(
            String patientId,
            List<Map<String, Object>> appointments,
            List<Map<String, Object>> prescriptions,
            List<Map<String, Object>> labReports,
            Map<String, Object> billing,
            List<Map<String, Object>> admissions
    ) {
        for (Map<String, Object> a : appointments) {
            String status = String.valueOf(a.get(KEY_STATUS));
            String refId = a.get("id") + ":" + status;
            if ("cancelled".equals(status)) {
                ensureNotification(patientId, "appointment", "Appointment Cancelled",
                        "Your appointment with " + a.get("doctor_name") + " on " + a.get("appointment_date") + " was cancelled.",
                        "appointment_status", refId, String.valueOf(a.get("updated_at")));
            } else if ("confirmed".equals(status) || "scheduled".equals(status)) {
                ensureNotification(patientId, "appointment", "Appointment " + ("confirmed".equals(status) ? "Confirmed" : "Scheduled"),
                        "Visit with " + a.get("doctor_name") + " on " + a.get("appointment_date") + " (" + a.get("time_slot") + "). Token: " + (a.get("queue_token") != null ? a.get("queue_token") : "Pending"),
                        "appointment_status", refId, String.valueOf(a.get("updated_at")));
            }
        }
        for (Map<String, Object> rx : prescriptions) {
            ensureNotification(patientId, "prescription", "New Prescription Issued",
                    "Prescription " + rx.get("id") + " issued by " + rx.get("doctor_name") + " for " + HelperUtil.str(rx, "diagnosis", "treatment") + ".",
                    "prescription", String.valueOf(rx.get("id")), String.valueOf(rx.get("created_at")));
        }
        for (Map<String, Object> lab : labReports) {
            if (Boolean.TRUE.equals(lab.get("is_published"))) {
                ensureNotification(patientId, "lab_report", "Verified Lab Report Published",
                        lab.get("test_name") + " (" + lab.get("id") + ") is verified and ready to view/download.",
                        "lab_report", String.valueOf(lab.get("id")), String.valueOf(lab.get("completed_at")));
            }
        }
        List<Map<String, Object>> invoices = (List<Map<String, Object>>) billing.getOrDefault("invoices", List.of());
        for (Map<String, Object> inv : invoices) {
            double due = HelperUtil.round2(HelperUtil.toDouble(inv.get("total_amount"), 0.0) - HelperUtil.toDouble(inv.get("paid_amount"), 0.0));
            if (due > 0.01 && !"paid".equals(String.valueOf(inv.get(KEY_STATUS)))) {
                ensureNotification(patientId, "billing", "Outstanding Bill Notice",
                        "Invoice " + inv.get("id") + " has an outstanding balance of $" + String.format("%.2f", due) + ".",
                        "invoice_due", String.valueOf(inv.get("id")), String.valueOf(inv.get("created_at")));
            }
        }
        for (Map<String, Object> adm : admissions) {
            if ("discharged".equals(String.valueOf(adm.get(KEY_STATUS)))) {
                ensureNotification(patientId, "admission", "Discharge Summary Published",
                        "Your inpatient stay (" + adm.get("id") + ") has been marked discharged. Summary is available in My Admissions.",
                        "admission_discharge", String.valueOf(adm.get("id")), String.valueOf(adm.get("discharge_date")));
            }
        }
    }

    private void ensureNotification(String patientId, String category, String title, String message, String refType, String refId, String createdAt) {
        Long exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM patient_notifications WHERE patient_id = ? AND ref_type = ? AND ref_id = ?",
                Long.class, patientId, refType, refId
        );
        if (exists != null && exists > 0) {
            return;
        }
        jdbc.update("""
                INSERT INTO patient_notifications (id, patient_id, category, title, message, ref_type, ref_id, is_read, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?)
                """,
                HelperUtil.generateId("NTF"), patientId, category, title, message, refType, refId,
                HelperUtil.isBlank(createdAt) || "null".equals(createdAt) ? HelperUtil.nowUtc() : createdAt
        );
    }

    private List<Map<String, Object>> listNotifications(String patientId) {
        return jdbc.queryForList(
                "SELECT * FROM patient_notifications WHERE patient_id = ? ORDER BY is_read ASC, created_at DESC LIMIT 50",
                patientId
        );
    }

    private static boolean isRadiologyOrder(Map<String, Object> order) {
        String combined = (HelperUtil.str(order, "test_category", "") + " " + HelperUtil.str(order, "sample_type", "") + " " + HelperUtil.str(order, "test_name", "")).toLowerCase();
        return combined.contains("imaging") || combined.contains("radiology") || combined.contains("x-ray") || combined.contains("mri") || combined.contains("ct ") || combined.contains("ultrasound");
    }

    private static int toFlag(Map<String, Object> data, Map<String, Object> fallback, String key) {
        if (!data.containsKey(key) || data.get(key) == null) {
            return HelperUtil.toInt(fallback.get(key), 0) != 0 ? 1 : 0;
        }
        Object v = data.get(key);
        if (v instanceof Boolean b) return b ? 1 : 0;
        if (v instanceof Number n) return n.intValue() != 0 ? 1 : 0;
        String s = String.valueOf(v);
        return ("true".equalsIgnoreCase(s) || "1".equals(s)) ? 1 : 0;
    }

    private static String nonBlankOr(Map<String, Object> data, Map<String, Object> fallback, String key) {
        String val = HelperUtil.str(data, key, "").trim();
        return val.isEmpty() ? HelperUtil.str(fallback, key, "") : val;
    }

    private static List<Map<String, String>> buildFaqs() {
        return List.of(
                Map.of("q", "How do I book or reschedule an appointment?", "a", "Open My Appointments or Find a Doctor, choose an available date and time slot, and confirm. Rescheduling is allowed while your appointment is scheduled or confirmed."),
                Map.of("q", "Why can't I see results for a recent blood test yet?", "a", "For clinical safety, only verified and published pathology reports are shown to patients. Pending tests display their sample collection and processing status."),
                Map.of("q", "How do I change my name, date of birth, or gender?", "a", "Identity details require staff verification. Submit an Identity Change Request under Help & Support and reception will verify your ID."),
                Map.of("q", "How can I pay an outstanding hospital invoice?", "a", "When an online payment gateway is enabled on the server, you can pay directly in Bills & Payments. Otherwise, please settle the invoice at the hospital billing counter and download your receipt here.")
        );
    }
}
