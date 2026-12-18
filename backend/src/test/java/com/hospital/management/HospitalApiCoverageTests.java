package com.hospital.management;

import com.hospital.management.config.GlobalExceptionHandler;
import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import com.hospital.management.security.JwtUtil;
import com.hospital.management.security.ScryptUtil;
import com.hospital.management.service.*;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
class HospitalApiCoverageTests {

    @Autowired private WebApplicationContext context;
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
    @Autowired private GlobalExceptionHandler exceptionHandler;

    private MockMvc mockMvc;
    private String adminToken;
    private String patientToken;
    private Cookie csrfCookie;

    private static final AuthUser ADMIN = new AuthUser("USR-ADMIN", "admin@hospital.org", "Dr. Arthur Vance", "admin");
    private static final AuthUser PATIENT_USER = new AuthUser("USR-PAT1", "patient.doe@hospital.org", "Eleanor Vance", "patient");

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        adminToken = (String) authService.login("admin@hospital.org", "Admin123!").get("token");
        patientToken = (String) authService.login("patient.doe@hospital.org", "Patient123!").get("token");

        MvcResult healthRes = mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andReturn();
        csrfCookie = healthRes.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(csrfCookie, "GET /api/health must issue XSRF-TOKEN cookie");
    }

    @Test
    void securityCsrfInterceptorAndExceptionHandler() throws Exception {
        // Mutating request without CSRF token must be rejected
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@hospital.org\",\"password\":\"Admin123!\"}"))
                .andExpect(status().isForbidden());

        // Missing or invalid Bearer token returns 401 JSON
        mockMvc.perform(get("/api/patients"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/api/patients").header("Authorization", "Bearer invalid.token.value"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        // Wrong role returns 403 JSON
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));

        // OPTIONS preflight allowed
        mockMvc.perform(options("/api/patients")).andExpect(status().isOk());

        // Direct exception handler coverage
        assertEquals(404, exceptionHandler.handleApiException(new ApiException(404, "Missing")).getStatusCode().value());
        assertEquals(400, exceptionHandler.handleBadRequest(new IllegalArgumentException("Bad input")).getStatusCode().value());
        assertEquals(500, exceptionHandler.handleGeneric(new RuntimeException("Boom")).getStatusCode().value());
        assertEquals(500, exceptionHandler.handleGeneric(new RuntimeException()).getStatusCode().value());

        // Scrypt & HelperUtil edge cases
        assertFalse(ScryptUtil.verifyPassword(null, "a:b"));
        assertFalse(ScryptUtil.verifyPassword("pw", "invalid"));
        assertFalse(ScryptUtil.verifyPassword("pw", "salt:zz"));
        assertFalse(ScryptUtil.verifyPassword("pw", "salt:abc"));
        assertEquals(5.0, HelperUtil.toDouble("bad", 5.0));
        assertEquals(7, HelperUtil.toInt("bad", 7));
        assertEquals(9L, HelperUtil.toLong("bad", 9L));
        assertEquals("fallback", HelperUtil.str(null, "k", "fallback"));
        assertNull(HelperUtil.strOrNull(null, "k"));
        assertThrows(ApiException.class, () -> jwtUtil.verifyToken("not-a-jwt"));
        assertThrows(ApiException.class, () -> jwtUtil.verifyToken("a.b.c"));
    }

    @Test
    void authControllerEndpointsAndProfileLifecycle() throws Exception {
        String email = "ctrl.user." + System.nanoTime() + "@hospital.org";
        String registerBody = String.format(
                "{\"email\":\"%s\",\"password\":\"Pass123!\",\"name\":\"Test User\",\"role\":\"patient\",\"phone\":\"+1-555-8800\"}",
                email
        );

        mockMvc.perform(post("/api/auth/register")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/auth/login")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\",\"password\":\"Pass123!\"}", email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        String userToken = (String) authService.login(email, "Pass123!").get("token");

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value(email));

        mockMvc.perform(put("/api/auth/profile")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Updated Test User\",\"phone\":\"+1-555-8899\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.name").value("Updated Test User"));

        mockMvc.perform(post("/api/auth/change-password")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"Pass123!\",\"newPassword\":\"NewPass456!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/auth/biometric/challenge")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\"}", email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.challenge").isNotEmpty());

        mockMvc.perform(post("/api/auth/biometric/register")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"deviceName\":\"Test Touch ID\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/auth/biometric/login")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\"}", email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        mockMvc.perform(post("/api/auth/otp/send")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\"}", email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void controllersEndToEndReadsAndMutations() throws Exception {
        // Admin endpoints
        mockMvc.perform(get("/api/admin/overview").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/audit-logs?module=auth&limit=5").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/settings").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(put("/api/admin/settings")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"custom_key_test\":\"enabled\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/beds?status=available").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());

        // Department, Doctor, Staff, Patient, Appointment, Billing, Lab, Pharmacy reads
        mockMvc.perform(get("/api/departments").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/departments/DEP-CARDIO").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/doctors?department_id=DEP-CARDIO&search=Chen").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/doctors/DOC-CHEN").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/doctors/DOC-CHEN/schedule?date=2026-12-30").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/staff?role=nurse&search=Clara").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/staff/roster").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/staff/STF-101").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/patients?status=admitted&search=Eleanor").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/patients/PAT-1001").header("Authorization", "Bearer " + patientToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/patients/PAT-1002").header("Authorization", "Bearer " + patientToken)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/appointments").header("Authorization", "Bearer " + patientToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/appointments/APT-1001").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/billing/invoices").header("Authorization", "Bearer " + patientToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/billing/patient-accounts").header("Authorization", "Bearer " + patientToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/billing/invoices/INV-1001").header("Authorization", "Bearer " + patientToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/billing/invoices/INV-1002").header("Authorization", "Bearer " + patientToken)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/billing/invoices/INV-1001/receipt").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/billing/payments").header("Authorization", "Bearer " + patientToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/billing/payment-methods").header("Authorization", "Bearer " + patientToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/billing/summary").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/lab/tests").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/lab/orders").header("Authorization", "Bearer " + patientToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/lab/orders/LBO-101").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/pharmacy/metrics").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/pharmacy/medicines?search=Lipitor").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/pharmacy/medicines/MED-ATOR").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/pharmacy/prescriptions").header("Authorization", "Bearer " + patientToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/pharmacy/prescriptions/RX-1001").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());

        // Verify controller POST/PUT/DELETE mutations via MockMvc
        mockMvc.perform(post("/api/admin/beds")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"room_number\":\"R-900\",\"bed_number\":\"B-1\",\"department_id\":\"DEP-CARDIO\",\"ward_type\":\"Private\",\"daily_rate\":280}"))
                .andExpect(status().isCreated());

        mockMvc.perform(put("/api/doctors/DOC-SHARMA/availability")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"available\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void serviceCrudAndValidationCoverage() {
        long suffix = System.nanoTime() % 100000;

        // Admin user + bed lifecycle
        Map<String, Object> bed = adminService.createBed(Map.of(
                "room_number", "W-" + suffix, "bed_number", "B1", "department_id", "DEP-CARDIO", "daily_rate", 200
        ), ADMIN);
        String bedId = String.valueOf(bed.get("id"));
        assertEquals("maintenance", adminService.updateBed(bedId, Map.of("status", "maintenance", "daily_rate", 220), ADMIN).get("status"));

        String createdUserEmail = "staff.admin." + suffix + "@hospital.org";
        Map<String, Object> createdUser = adminService.createUser(Map.of(
                "email", createdUserEmail, "password", "Init123!", "name", "Admin Created", "role", "staff"
        ), ADMIN);
        String createdUserId = String.valueOf(createdUser.get("id"));
        assertEquals(0, adminService.toggleUserStatus(createdUserId, false, ADMIN).get("is_active"));
        assertThrows(ApiException.class, () -> adminService.toggleUserStatus("USR-ADMIN", false, ADMIN));

        // Department CRUD
        Map<String, Object> dept = departmentService.create(Map.of(
                "name", "Oncology " + suffix, "code", "ONC" + suffix, "head_doctor_id", "DOC-CHEN", "floor", "5th"
        ), ADMIN);
        String deptId = String.valueOf(dept.get("id"));
        assertEquals("6th", departmentService.update(deptId, Map.of("floor", "6th", "head_doctor_id", ""), ADMIN).get("floor"));

        // Doctor CRUD
        Map<String, Object> doc = doctorService.create(Map.of(
                "name", "Dr. Test " + suffix,
                "email", "doc." + suffix + "@hospital.org",
                "department_id", deptId,
                "specialization", "Oncology",
                "license_number", "LIC-" + suffix,
                "create_user_account", true
        ), ADMIN);
        String docId = String.valueOf(doc.get("id"));
        assertEquals("Suite 999", doctorService.update(docId, Map.of("room_number", "Suite 999", "consultation_fee", 190), ADMIN).get("room_number"));
        assertEquals("on_leave", doctorService.updateAvailability(docId, "on_leave", ADMIN).get("availability_status"));
        assertNotNull(doctorService.getSchedule(docId, "2027-01-10").get("schedule"));
        assertThrows(ApiException.class, () -> departmentService.delete(deptId, ADMIN));
        assertEquals(true, doctorService.delete(docId, ADMIN).get("success"));
        assertEquals(true, departmentService.delete(deptId, ADMIN).get("success"));

        // Staff CRUD
        Map<String, Object> staff = staffService.create(Map.of(
                "name", "Nurse Test " + suffix, "email", "nurse." + suffix + "@hospital.org", "role", "nurse", "department_id", "DEP-CARDIO", "create_user_account", true
        ), ADMIN);
        String staffId = String.valueOf(staff.get("id"));
        assertEquals("evening", staffService.update(staffId, Map.of("shift", "evening", "department_id", "DEP-NEURO"), ADMIN).get("shift"));
        assertFalse(staffService.getAll(Map.of("shift", "evening", "status", "active")).isEmpty());
        assertEquals(true, staffService.delete(staffId, ADMIN).get("success"));

        // Patient update, medical record (with Map vitals), and delete
        Map<String, Object> pat = patientService.create(Map.of(
                "first_name", "Arthur", "last_name", "Pendleton", "date_of_birth", "1988-05-12", "gender", "Male", "phone", "+1-555-" + suffix,
                "email", "arthur." + suffix + "@example.com", "create_portal_account", true
        ), ADMIN);
        String patId = String.valueOf(pat.get("id"));
        assertEquals("O-", patientService.update(patId, Map.of("blood_group", "O-", "first_name", "Art"), ADMIN).get("blood_group"));
        Map<String, Object> rec = patientService.addMedicalRecord(patId, Map.of(
                "doctor_id", "DOC-CHEN", "diagnosis", "Healthy", "vitals", Map.of("bp", "120/80")
        ), ADMIN);
        assertNotNull(rec.get("id"));
        assertEquals(true, patientService.delete(patId, ADMIN).get("success"));

        // Appointment reschedule & cancel
        Map<String, Object> apt = appointmentService.create(Map.of(
                "patient_id", "PAT-1003", "doctor_id", "DOC-HAYES", "appointment_date", "2027-03-14", "time_slot", "09:00 AM - 09:30 AM"
        ), ADMIN);
        String aptId = String.valueOf(apt.get("id"));
        assertEquals("2027-03-15", appointmentService.reschedule(aptId, Map.of("appointment_date", "2027-03-15", "time_slot", "10:00 AM - 10:30 AM"), ADMIN).get("appointment_date"));
        assertEquals("cancelled", appointmentService.cancel(aptId, "Patient requested", ADMIN).get("status"));

        // Lab test + order + delete
        Map<String, Object> labTest = labService.createTest(Map.of("name", "Vitamin D " + suffix, "code", "VITD" + suffix, "price", 80), ADMIN);
        String testId = String.valueOf(labTest.get("id"));
        Map<String, Object> order = labService.createOrder(Map.of("patient_id", "PAT-1003", "test_id", testId, "doctor_id", "DOC-CHEN"), ADMIN);
        String orderId = String.valueOf(order.get("id"));
        assertFalse(labService.getAllOrders(Map.of("status", "ordered", "search", "Sophia")).isEmpty());
        assertEquals(true, labService.deleteOrder(orderId, ADMIN).get("success"));

        // Pharmacy medicine CRUD + stock adjustment + prescription cancel
        Map<String, Object> med = pharmacyService.createMedicine(Map.of(
                "name", "Ibuprofen " + suffix, "category", "Analgesics", "stock_quantity", 10, "reorder_level", 15, "unit_price", 2.5
        ), ADMIN);
        String medId = String.valueOf(med.get("id"));
        assertEquals("low_stock", med.get("status"));
        assertEquals("in_stock", pharmacyService.adjustStock(medId, Map.of("adjustment", 25), ADMIN).get("status"));
        assertEquals("Ibuprofen Updated", pharmacyService.updateMedicine(medId, Map.of("name", "Ibuprofen Updated"), ADMIN).get("name"));
        assertNotNull(pharmacyService.getSummaryMetrics().get("totalMedicines"));

        Map<String, Object> rx = pharmacyService.createPrescription(Map.of(
                "patient_id", "PAT-1003", "items", List.of(Map.of("medicine_id", medId, "quantity", 2))
        ), ADMIN);
        assertEquals("cancelled", pharmacyService.cancelPrescription(String.valueOf(rx.get("id")), "Changed plan", ADMIN).get("status"));

        // Billing payment methods + bank transfer masking + summary + receipt + validation
        Map<String, Object> bankPm = billingService.addPaymentMethod(Map.of(
                "method_type", "bank_transfer", "provider", "Wells", "account_number", "1234567890"
        ), PATIENT_USER);
        assertEquals("**** 7890", bankPm.get("masked_account"));
        assertEquals(1, ((Number) billingService.setDefaultPaymentMethod(String.valueOf(bankPm.get("id")), PATIENT_USER).get("is_default")).intValue());
        assertEquals(true, billingService.deletePaymentMethod(String.valueOf(bankPm.get("id")), PATIENT_USER).get("success"));
        assertNotNull(billingService.getSummary().get("financials"));
        assertNotNull(billingService.getReceipt("INV-1001").get("hospital"));
        assertTrue(billingService.createRegistrationInvoice("").isEmpty());
        assertTrue(billingService.createRegistrationInvoice("PAT-MISSING").isEmpty());
        assertFalse(billingService.getAllInvoices(Map.of("from_date", "2020-01-01", "to_date", "2099-12-31", "search", "INV")).isEmpty());
    }
}
