package com.hospital.management;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import com.hospital.management.security.JwtUtil;
import com.hospital.management.security.ScryptUtil;
import com.hospital.management.service.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
class HospitalManagementApplicationTests {

    @Autowired private AuthService authService;
    @Autowired private AdminService adminService;
    @Autowired private PatientService patientService;
    @Autowired private DoctorService doctorService;
    @Autowired private AppointmentService appointmentService;
    @Autowired private DepartmentService departmentService;
    @Autowired private StaffService staffService;
    @Autowired private BillingService billingService;
    @Autowired private LabService labService;
    @Autowired private PharmacyService pharmacyService;
    @Autowired private JwtUtil jwtUtil;

    private static final AuthUser ADMIN = new AuthUser("USR-ADMIN", "admin@hospital.org", "Dr. Arthur Vance", "admin");

    @Test
    void contextLoadsAndScryptMatchesNodeJs() {
        String nodeHash = "d79d98142cc371a27bd6486a734a2d5c:4e6fee001bcf1bc47c27800502aacd7d1c1cd8bf5282cc8ba8f288d822fe1c155c6e4c446c2978a4aee587d8c801cbcee40610242ac268c3fbd418ef5b08b85f";
        assertTrue(ScryptUtil.verifyPassword("Admin123!", nodeHash), "Must verify Node.js scrypt hash");
        assertFalse(ScryptUtil.verifyPassword("WrongPass", nodeHash));

        String javaHash = ScryptUtil.hashPassword("SecretPass123");
        assertTrue(ScryptUtil.verifyPassword("SecretPass123", javaHash));
    }

    @Test
    void authLoginOtpBiometricAndRegisterFlow() {
        Map<String, Object> loginRes = authService.login("admin@hospital.org", "Admin123!");
        String token = (String) loginRes.get("token");
        assertNotNull(token);
        Map<String, Object> claims = jwtUtil.verifyToken(token);
        assertEquals("admin", claims.get("role"));

        Map<String, Object> otpSent = authService.sendOtp("admin@hospital.org", "login");
        String code = (String) otpSent.get("code");
        assertNotNull(code);
        Map<String, Object> otpVerified = authService.verifyOtp("admin@hospital.org", code, "login");
        assertNotNull(otpVerified.get("token"));

        // Unsigned legacy biometric bypass must be rejected (501) until cryptographic WebAuthn verification is implemented
        ApiException bioEx = assertThrows(ApiException.class,
                () -> authService.loginWithBiometric("admin@hospital.org", "fp-cred-admin"));
        assertEquals(501, bioEx.getStatusCode());

        String uniqueEmail = "new.patient." + System.nanoTime() + "@hospital.org";
        Map<String, Object> regRes = authService.register(Map.of(
                "email", uniqueEmail,
                "password", "Patient123!",
                "name", "Clara Oswald",
                "role", "patient",
                "phone", "+1-555-9999"
        ));
        assertNotNull(regRes.get("token"));
        List<Map<String, Object>> accounts = billingService.getPatientBillingAccounts(Map.of("search", "Clara Oswald"));
        assertFalse(accounts.isEmpty(), "Self-registered patient must have billing account");

        // OTP login via existing account's mobile number must dispatch to both email and SMS
        Map<String, Object> phoneOtpSent = authService.sendOtp(Map.of("identifier", "555-100-0001", "purpose", "login"));
        assertNotNull(phoneOtpSent.get("code"));
        @SuppressWarnings("unchecked")
        Map<String, Object> channels = (Map<String, Object>) phoneOtpSent.get("channels");
        assertTrue(channels.containsKey("email"), "Should resolve and target account email");
        assertTrue(channels.containsKey("sms"), "Should target account mobile number");
        Map<String, Object> phoneOtpVerified = authService.verifyOtp(Map.of(
                "identifier", "+1 555-100-0001",
                "code", String.valueOf(phoneOtpSent.get("code")),
                "purpose", "login"
        ));
        assertNotNull(phoneOtpVerified.get("token"));

        // OTP login for unregistered user providing both email and mobile auto-provisions patient + billing
        String customEmail = "otp.tester." + System.nanoTime() + "@example.com";
        String customPhone = "+1 555 222 8899";
        Map<String, Object> dualOtpSent = authService.sendOtp(Map.of("email", customEmail, "phone", customPhone));
        @SuppressWarnings("unchecked")
        Map<String, Object> dualChannels = (Map<String, Object>) dualOtpSent.get("channels");
        assertEquals(2, dualChannels.size());
        Map<String, Object> dualOtpVerified = authService.verifyOtp(Map.of(
                "email", customEmail,
                "phone", customPhone,
                "code", String.valueOf(dualOtpSent.get("code"))
        ));
        assertNotNull(dualOtpVerified.get("token"));
        @SuppressWarnings("unchecked")
        Map<String, Object> provisionedUser = (Map<String, Object>) dualOtpVerified.get("user");
        assertEquals("patient", provisionedUser.get("role"));
        assertEquals(customPhone, provisionedUser.get("phone"));

        // Mobile-only OTP login auto-provisions without SQL NOT NULL violations
        String mobileOnly = "+1 555 333 7788";
        Map<String, Object> mobileOnlySent = authService.sendOtp(Map.of("identifier", mobileOnly));
        Map<String, Object> mobileOnlyVerified = authService.verifyOtp(Map.of(
                "identifier", mobileOnly,
                "code", String.valueOf(mobileOnlySent.get("code"))
        ));
        assertNotNull(mobileOnlyVerified.get("token"));
    }

    @Test
    void patientRegistrationBillingAndClinicalLifecycle() {
        Map<String, Object> created = patientService.create(Map.of(
                "first_name", "Gwendolyn",
                "last_name", "Harcourt",
                "date_of_birth", "1992-04-18",
                "gender", "Female",
                "blood_group", "AB+",
                "phone", "+1-555-0188",
                "insurance_provider", "Blue Cross Shield",
                "insurance_policy_number", "BCS-8811"
        ), ADMIN);

        String patId = (String) created.get("id");
        assertNotNull(patId);

        List<Map<String, Object>> invoices = billingService.getAllInvoices(Map.of("patient_id", patId));
        assertEquals(1, invoices.size());
        assertEquals(52.5, ((Number) invoices.get(0).get("total_amount")).doubleValue());

        List<Map<String, Object>> accounts = billingService.getPatientBillingAccounts(Map.of("patient_id", patId));
        assertEquals(1, accounts.size());
        assertEquals("Claim Pending Verification", accounts.get(0).get("claim_status"));

        Map<String, Object> updated = patientService.admit(patId, Map.of("bed_id", "BED-PVT-301", "reason", "Observation"), ADMIN);
        assertEquals("admitted", updated.get("status"));

        Map<String, Object> discharged = patientService.discharge(patId, Map.of("notes", "Stable"), ADMIN);
        assertEquals("discharged", discharged.get("status"));
    }

    @Test
    void appointmentConflictAndBillingGeneration() {
        Map<String, Object> apt = appointmentService.create(Map.of(
                "patient_id", "PAT-1003",
                "doctor_id", "DOC-KIM",
                "appointment_date", "25/12/2026",
                "time_slot", "09:00 AM - 09:30 AM",
                "reason", "Knee evaluation"
        ), ADMIN);
        String aptId = (String) apt.get("id");
        assertEquals("2026-12-25", apt.get("appointment_date"));

        Map<String, Object> conflictReq = Map.of(
                "patient_id", "PAT-1004",
                "doctor_id", "DOC-KIM",
                "appointment_date", "2026-12-25",
                "time_slot", "09:00 AM - 09:30 AM"
        );
        assertThrows(ApiException.class, () -> appointmentService.create(conflictReq, ADMIN));

        appointmentService.updateStatus(aptId, "completed", Map.of(), ADMIN);
        List<Map<String, Object>> allInv = billingService.getAllInvoices(Map.of("patient_id", "PAT-1003"));
        assertTrue(allInv.stream().anyMatch(i -> aptId.equals(i.get("appointment_id"))));
    }

    @Test
    void labPharmacyStaffDepartmentAdminFlow() {
        assertFalse(departmentService.getAll().isEmpty());
        assertFalse(doctorService.getAll(Map.of()).isEmpty());
        assertFalse(staffService.getRoster().isEmpty());

        Map<String, Object> order = labService.createOrder(Map.of("patient_id", "PAT-1001", "test_id", "LAB-CBC"), ADMIN);
        String orderId = (String) order.get("id");
        Map<String, Object> done = labService.updateOrderStatus(orderId, "completed", Map.of("result_value", "WBC 6.4 K/uL"), ADMIN);
        assertEquals("completed", done.get("status"));

        Map<String, Object> rx = pharmacyService.createPrescription(Map.of(
                "patient_id", "PAT-1001",
                "diagnosis", "Cholesterol",
                "items", List.of(Map.of("medicine_id", "MED-ATOR", "quantity", 5))
        ), ADMIN);
        Map<String, Object> dispensed = pharmacyService.dispensePrescription((String) rx.get("id"), ADMIN);
        assertEquals("dispensed", dispensed.get("status"));

        Map<String, Object> overview = adminService.getOverview();
        assertNotNull(overview.get("metrics"));
        assertFalse(adminService.getSettings().isEmpty());
    }

    @Test
    void paymentMethodsAndPaymentsFlow() {
        AuthUser patientUser = new AuthUser("USR-PAT1", "patient.doe@hospital.org", "Eleanor Vance", "patient");
        List<Map<String, Object>> initialMethods = billingService.getPaymentMethods(patientUser);
        assertFalse(initialMethods.isEmpty(), "Seeded payment methods must exist");

        Map<String, Object> addedCard = billingService.addPaymentMethod(Map.of(
                "method_type", "credit_card",
                "provider", "Mastercard",
                "account_number", "5412751234569876",
                "expiry", "11/28",
                "is_default", true
        ), patientUser);
        assertEquals("**** **** **** 9876", addedCard.get("masked_account"));
        assertEquals(1, ((Number) addedCard.get("is_default")).intValue());

        Map<String, Object> addedUpi = billingService.addPaymentMethod(Map.of(
                "method_type", "upi",
                "provider", "PhonePe",
                "account_number", "eleanor@ybl"
        ), patientUser);
        assertEquals("eleanor@ybl", addedUpi.get("masked_account"));

        Map<String, Object> inv = billingService.createInvoice(Map.of(
                "patient_id", "PAT-1001",
                "items", List.of(Map.of("description", "ECG Test", "item_type", "laboratory", "quantity", 1, "unit_price", 100.0))
        ), ADMIN);
        Map<String, Object> paidInv = billingService.recordPayment((String) inv.get("id"), Map.of(
                "amount", 105.0,
                "payment_method", "upi"
        ), patientUser);
        assertEquals("paid", paidInv.get("status"));

        List<Map<String, Object>> payments = billingService.getAllPayments(Map.of("payment_method", "upi"));
        assertFalse(payments.isEmpty());

        billingService.deletePaymentMethod((String) addedUpi.get("id"), patientUser);
    }

    @Test
    void otpNotificationChannelsAndAuthValidation() throws Exception {
        HttpServer mockSms = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        int port = mockSms.getAddress().getPort();
        mockSms.createContext("/2010-04-01/Accounts/AC_TEST/Messages.json", ex -> {
            byte[] ok = "{\"sid\":\"SM1\"}".getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(201, ok.length);
            ex.getResponseBody().write(ok);
            ex.close();
        });
        mockSms.createContext("/fast2sms", ex -> {
            byte[] fail = "{\"return\":false}".getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(400, fail.length);
            ex.getResponseBody().write(fail);
            ex.close();
        });
        mockSms.createContext("/fast2sms-ok", ex -> {
            byte[] ok = "{\"return\":true}".getBytes(StandardCharsets.UTF_8);
            ex.sendResponseHeaders(200, ok.length);
            ex.getResponseBody().write(ok);
            ex.close();
        });
        mockSms.start();

        OtpNotificationService svc = new OtpNotificationService();
        try {
            ReflectionTestUtils.setField(svc, "defaultCountryCode", "+91");
            ReflectionTestUtils.setField(svc, "smtpHost", "127.0.0.1");
            ReflectionTestUtils.setField(svc, "smtpPort", 1);
            ReflectionTestUtils.setField(svc, "smtpUser", "u@hospital.org");
            ReflectionTestUtils.setField(svc, "smtpPass", "secret");
            ReflectionTestUtils.setField(svc, "smtpFrom", "noreply@hospital.org");
            ReflectionTestUtils.setField(svc, "twilioSid", "AC_TEST");
            ReflectionTestUtils.setField(svc, "twilioToken", "TOK_TEST");
            ReflectionTestUtils.setField(svc, "twilioFrom", "+15550001111");
            ReflectionTestUtils.setField(svc, "twilioApiBaseUrl", "http://127.0.0.1:" + port);

            @SuppressWarnings("unchecked")
            Map<String, Object> twilioRes = svc.dispatchOtp("admin@hospital.org", "7079543041", "654321", "Admin");
            assertTrue((Boolean) twilioRes.get("liveSent"));
            @SuppressWarnings("unchecked")
            Map<String, Object> channels = (Map<String, Object>) twilioRes.get("channels");
            assertEquals("failed", ((Map<?, ?>) channels.get("email")).get("status"));
            assertEquals("sent", ((Map<?, ?>) channels.get("sms")).get("status"));

            // Twilio unreachable branch (empty recipientName fallback & catch branch)
            ReflectionTestUtils.setField(svc, "twilioApiBaseUrl", "http://127.0.0.1:1");
            Map<String, Object> twilioErr = svc.dispatchOtp(null, "9876543210", "112233", "");
            assertFalse((Boolean) twilioErr.get("liveSent"));

            // Switch from Twilio to Fast2SMS failure branch
            ReflectionTestUtils.setField(svc, "twilioSid", "");
            ReflectionTestUtils.setField(svc, "fast2SmsApiKey", "KEY_TEST");
            ReflectionTestUtils.setField(svc, "fast2SmsApiUrl", "http://127.0.0.1:" + port + "/fast2sms");
            Map<String, Object> fastRes = svc.dispatchOtp(null, "+919876543210", "123456", "Guest");
            assertFalse((Boolean) fastRes.get("liveSent"));

            // Fast2SMS 200 OK branch
            ReflectionTestUtils.setField(svc, "fast2SmsApiUrl", "http://127.0.0.1:" + port + "/fast2sms-ok");
            Map<String, Object> fastOk = svc.dispatchOtp(null, "+919876543210", "123456", "Guest");
            assertTrue((Boolean) fastOk.get("liveSent"));
        } finally {
            mockSms.stop(0);
        }

        // Auth validation and non-login OTP + biometric enrollment branches
        Map<String, Object> blankIdReq = Map.of("identifier", "", "purpose", "login");
        Map<String, Object> badEmailReq = Map.of("email", "not-an-email", "purpose", "login");
        Map<String, Object> badPhoneReq = Map.of("phone", "123", "purpose", "login");
        Map<String, Object> badOtpReq = Map.of("email", "admin@hospital.org", "code", "000000");
        assertThrows(ApiException.class, () -> authService.sendOtp(blankIdReq));
        assertThrows(ApiException.class, () -> authService.sendOtp(badEmailReq));
        assertThrows(ApiException.class, () -> authService.sendOtp(badPhoneReq));
        assertThrows(ApiException.class, () -> authService.verifyOtp(badOtpReq));

        Map<String, Object> regOtp = authService.sendOtp("pending.verify@example.com", "register");
        Map<String, Object> regVerified = authService.verifyOtp("pending.verify@example.com", String.valueOf(regOtp.get("code")), "register");
        assertEquals(true, regVerified.get("verified"));

        // Auto-provision patient via phone OTP login (exercises maskPhone + phone auto-provisioning)
        Map<String, Object> phoneOtp = authService.sendOtp(Map.of("phone", "+917079543041", "purpose", "login"));
        assertNotNull(phoneOtp.get("phoneMask"));
        Map<String, Object> phoneLogin = authService.verifyOtp(Map.of("phone", "+917079543041", "code", String.valueOf(phoneOtp.get("code")), "purpose", "login"));
        assertNotNull(phoneLogin.get("token"));

        // Auto-provision patient via email OTP login (exercises maskEmail + email auto-provisioning)
        Map<String, Object> emailOtp = authService.sendOtp(Map.of("email", "otp.patient@example.com", "purpose", "login"));
        assertNotNull(emailOtp.get("emailMask"));
        Map<String, Object> emailLogin = authService.verifyOtp(Map.of("email", "otp.patient@example.com", "code", String.valueOf(emailOtp.get("code")), "purpose", "login"));
        assertNotNull(emailLogin.get("token"));

        assertEquals(4, HelperUtil.generateOtp(4).length());
        assertEquals(6, HelperUtil.generateOtp(6).length());

        Map<String, Object> bioReg = authService.registerBiometric("USR-ADMIN", Map.of("deviceName", "MacBook Touch ID"));
        assertEquals(true, bioReg.get("success"));
        assertNotNull(authService.getBiometricChallenge("admin@hospital.org").get("challenge"));
        assertNotNull(HelperUtil.generateBiometricChallenge());
    }
}
