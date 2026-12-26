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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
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
    @Autowired private ObjectMapper objectMapper;

    private MockMvc mockMvc;
    private String adminToken;
    private String patientToken;
    private Cookie csrfCookie;

    private static final AuthUser ADMIN = new AuthUser("USR-ADMIN", "admin@hospital.org", "Dr. Arthur Vance", "admin");
    private static final AuthUser PATIENT_USER = new AuthUser("USR-PAT1", "patient.doe@hospital.org", "Eleanor Vance", "patient");
    private static final AuthUser OTHER_PATIENT = new AuthUser("USR-OTHER", "other@hospital.org", "Other Patient", "patient");
    private static final AuthUser DOCTOR_USER = new AuthUser("USR-DOC1", "doctor.chen@hospital.org", "Dr. Emily Chen, MD", "doctor");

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
    void securityCsrfAndInterceptorChecks() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@hospital.org\",\"password\":\"Admin123!\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/patients"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/api/patients").header("Authorization", "Bearer invalid.token.value"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(options("/api/patients")).andExpect(status().isOk());
    }

    @Test
    void exceptionHandlerAndUtilityEdgeCases() {
        assertEquals(404, exceptionHandler.handleApiException(new ApiException(404, "Missing")).getStatusCode().value());
        assertEquals(400, exceptionHandler.handleBadRequest(new IllegalArgumentException("Bad input")).getStatusCode().value());
        assertEquals(500, exceptionHandler.handleGeneric(new RuntimeException("Boom")).getStatusCode().value());
        assertEquals(500, exceptionHandler.handleGeneric(new RuntimeException()).getStatusCode().value());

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
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content(registerBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/auth/login")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(String.format("{\"email\":\"%s\",\"password\":\"Pass123!\"}", email)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());

        String userToken = (String) authService.login(email, "Pass123!").get("token");

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value(email));

        mockMvc.perform(put("/api/auth/profile")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Updated Test User\",\"phone\":\"+1-555-8899\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.name").value("Updated Test User"));

        mockMvc.perform(post("/api/auth/change-password")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"Pass123!\",\"newPassword\":\"NewPass456!\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/biometric/challenge")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content(String.format("{\"email\":\"%s\"}", email)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/biometric/register")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"deviceName\":\"Test Touch ID\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/auth/biometric/login")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content(String.format("{\"email\":\"%s\"}", email)))
                .andExpect(status().isNotImplemented());

        mockMvc.perform(post("/api/auth/otp/send")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON).content(String.format("{\"email\":\"%s\"}", email)))
                .andExpect(status().isOk());
    }

    @Test
    void coreAdminAndDirectoryControllerReads() throws Exception {
        mockMvc.perform(get("/api/admin/overview").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/audit-logs?module=auth&limit=5").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/settings").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(put("/api/admin/settings")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"custom_key_test\":\"enabled\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/beds?status=available").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/departments").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/departments/DEP-CARDIO").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/doctors?department_id=DEP-CARDIO&search=Chen").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/doctors/DOC-CHEN").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/doctors/DOC-CHEN/schedule?date=2026-12-30").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/staff?role=nurse&search=Clara").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/staff/roster").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/staff/STF-101").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
    }

    @Test
    void clinicalAndBillingControllerEndpoints() throws Exception {
        mockMvc.perform(get("/api/patients?status=admitted&search=Eleanor").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/patients/PAT-1001").header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lab_orders").isArray());
        mockMvc.perform(get("/api/patients/me").header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value("PAT-1001"))
                .andExpect(jsonPath("$.data.name").value("Eleanor Vance"));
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
        mockMvc.perform(get("/api/lab/orders/LBO-101").header("Authorization", "Bearer " + patientToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/lab/orders/LBO-102").header("Authorization", "Bearer " + patientToken)).andExpect(status().isForbidden());
        mockMvc.perform(post("/api/lab/orders")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"patient_id\":\"PAT-1002\",\"test_id\":\"LAB-CBC\",\"scheduled_date\":\"2026-12-25\",\"time_slot\":\"07:00 AM - 08:00 AM (Fasting)\",\"collection_type\":\"home_collection\",\"notes\":\"Fasting blood panel\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.patient_id").value("PAT-1001"))
                .andExpect(jsonPath("$.data.scheduled_date").value("2026-12-25"))
                .andExpect(jsonPath("$.data.time_slot").value("07:00 AM - 08:00 AM (Fasting)"))
                .andExpect(jsonPath("$.data.collection_type").value("home_collection"));
        mockMvc.perform(get("/api/pharmacy/metrics").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/pharmacy/medicines?search=Lipitor").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/pharmacy/medicines/MED-ATOR").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/pharmacy/prescriptions").header("Authorization", "Bearer " + patientToken)).andExpect(status().isOk());
        mockMvc.perform(get("/api/pharmacy/prescriptions/RX-1001").header("Authorization", "Bearer " + adminToken)).andExpect(status().isOk());
    }

    @Test
    void adminAndBillingControllerMutations() throws Exception {
        mockMvc.perform(post("/api/admin/beds")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"room_number\":\"R-900\",\"bed_number\":\"B-1\",\"department_id\":\"DEP-CARDIO\",\"ward_type\":\"Private\",\"daily_rate\":280}"))
                .andExpect(status().isCreated());

        long suffix = System.nanoTime() % 100000;
        String userBody = String.format(
                "{\"email\":\"toggle.%d@hospital.org\",\"password\":\"Pass123!\",\"name\":\"Toggle User\",\"role\":\"staff\"}",
                suffix
        );
        mockMvc.perform(post("/api/admin/users")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content(userBody))
                .andExpect(status().isCreated());

        String toggleId = (String) adminService.getUsers().stream()
                .filter(u -> ("toggle." + suffix + "@hospital.org").equals(u.get("email")))
                .findFirst().orElseThrow().get("id");

        for (String payload : List.of("{\"is_active\":false}", "{\"is_active\":1}", "{\"is_active\":\"false\"}", "{\"is_active\":\"true\"}")) {
            mockMvc.perform(put("/api/admin/users/" + toggleId + "/status")
                            .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                            .header("Authorization", "Bearer " + adminToken)
                            .contentType(MediaType.APPLICATION_JSON).content(payload))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(put("/api/doctors/DOC-SHARMA/availability")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"available\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/billing/invoices/INV-1002/payments")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"amount\":10,\"payment_method\":\"upi\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void directoryAndPatientServiceCrudCoverage() {
        long suffix = System.nanoTime() % 100000;

        Map<String, Object> bed = adminService.createBed(Map.of(
                "room_number", "W-" + suffix, "bed_number", "B1", "department_id", "DEP-CARDIO", "daily_rate", 200
        ), ADMIN);
        String bedId = String.valueOf(bed.get("id"));
        assertEquals("maintenance", adminService.updateBed(bedId, Map.of("status", "maintenance", "daily_rate", 220), ADMIN).get("status"));
        assertThrows(ApiException.class, () -> adminService.toggleUserStatus("USR-ADMIN", false, ADMIN));

        Map<String, Object> dept = departmentService.create(Map.of(
                "name", "Oncology " + suffix, "code", "ONC" + suffix, "head_doctor_id", "DOC-CHEN", "floor", "5th"
        ), ADMIN);
        String deptId = String.valueOf(dept.get("id"));
        assertEquals("6th", departmentService.update(deptId, Map.of("floor", "6th", "head_doctor_id", ""), ADMIN).get("floor"));

        Map<String, Object> doc = doctorService.create(Map.of(
                "name", "Dr. Test " + suffix, "email", "doc." + suffix + "@hospital.org",
                "department_id", deptId, "specialization", "Oncology", "license_number", "LIC-" + suffix,
                "create_user_account", true
        ), ADMIN);
        String docId = String.valueOf(doc.get("id"));
        assertEquals("Suite 999", doctorService.update(docId, Map.of("room_number", "Suite 999", "consultation_fee", 190), ADMIN).get("room_number"));
        assertEquals("on_leave", doctorService.updateAvailability(docId, "on_leave", ADMIN).get("availability_status"));
        assertNotNull(doctorService.getSchedule(docId, "2027-01-10").get("schedule"));
        assertThrows(ApiException.class, () -> departmentService.delete(deptId, ADMIN));
        assertEquals(true, doctorService.delete(docId, ADMIN).get("success"));
        assertEquals(true, departmentService.delete(deptId, ADMIN).get("success"));

        Map<String, Object> staff = staffService.create(Map.of(
                "name", "Nurse Test " + suffix, "email", "nurse." + suffix + "@hospital.org", "role", "nurse",
                "department_id", "DEP-CARDIO", "create_user_account", true
        ), ADMIN);
        String staffId = String.valueOf(staff.get("id"));
        assertEquals("evening", staffService.update(staffId, Map.of("shift", "evening", "department_id", "DEP-NEURO"), ADMIN).get("shift"));
        assertFalse(staffService.getAll(Map.of("shift", "evening", "status", "active")).isEmpty());
        assertEquals(true, staffService.delete(staffId, ADMIN).get("success"));

        Map<String, Object> pat = patientService.create(Map.of(
                "first_name", "Arthur", "last_name", "Pendleton", "date_of_birth", "1988-05-12", "gender", "Male",
                "phone", "+1-555-" + suffix, "email", "arthur." + suffix + "@example.com", "create_portal_account", true
        ), ADMIN);
        String patId = String.valueOf(pat.get("id"));
        assertEquals("O-", patientService.update(patId, Map.of("blood_group", "O-", "first_name", "Art"), ADMIN).get("blood_group"));
        assertNotNull(patientService.addMedicalRecord(patId, Map.of(
                "doctor_id", "DOC-CHEN", "diagnosis", "Healthy", "vitals", Map.of("bp", "120/80")
        ), DOCTOR_USER).get("id"));
        assertEquals(true, patientService.delete(patId, ADMIN).get("success"));
    }

    @Test
    void appointmentLabPharmacyAndBillingBranchCoverage() {
        long suffix = System.nanoTime() % 100000;

        // Appointment lookup by name / regex / reschedule conflict / invalid status / cancel
        Map<String, Object> apt = appointmentService.create(Map.of(
                "patient_id", "Sophia Martinez", "doctor_id", "Dr. Laura Hayes", "appointment_date", "2027-03-14", "time_slot", "09:00 AM - 09:30 AM"
        ), ADMIN);
        String aptId = String.valueOf(apt.get("id"));
        assertEquals("2027-03-15", appointmentService.reschedule(aptId, Map.of("appointment_date", "2027-03-15", "time_slot", "10:00 AM - 10:30 AM"), ADMIN).get("appointment_date"));
        assertEquals("cancelled", appointmentService.cancel(aptId, "Patient requested", ADMIN).get("status"));
        Map<String, Object> emptyExtras = Map.of();
        assertThrows(ApiException.class, () -> appointmentService.updateStatus(aptId, "invalid_status", emptyExtras, ADMIN));

        // Lab test + order + delete
        Map<String, Object> labTest = labService.createTest(Map.of("name", "Vitamin D " + suffix, "code", "VITD" + suffix, "price", 80), ADMIN);
        Map<String, Object> order = labService.createOrder(Map.of("patient_id", "PAT-1003", "test_id", labTest.get("id"), "doctor_id", "DOC-CHEN"), DOCTOR_USER);
        String orderId = String.valueOf(order.get("id"));
        assertFalse(labService.getAllOrders(Map.of("status", "ordered", "search", "Sophia")).isEmpty());
        assertEquals(true, labService.deleteOrder(orderId, ADMIN).get("success"));

        // Pharmacy CRUD, adjust errors, out-of-stock, dispense/cancel errors
        Map<String, Object> med = pharmacyService.createMedicine(Map.of(
                "name", "Ibuprofen " + suffix, "category", "Analgesics", "stock_quantity", 10, "reorder_level", 15, "unit_price", 2.5
        ), ADMIN);
        String medId = String.valueOf(med.get("id"));
        assertEquals("low_stock", med.get("status"));
        assertEquals("in_stock", pharmacyService.adjustStock(medId, Map.of("adjustment", 25), ADMIN).get("status"));
        Map<String, Object> zeroAdj = Map.of("adjustment", 0);
        Map<String, Object> tooLowAdj = Map.of("adjustment", -500);
        assertThrows(ApiException.class, () -> pharmacyService.adjustStock(medId, zeroAdj, ADMIN));
        assertThrows(ApiException.class, () -> pharmacyService.adjustStock(medId, tooLowAdj, ADMIN));
        assertEquals("Ibuprofen Updated", pharmacyService.updateMedicine(medId, Map.of("name", "Ibuprofen Updated"), ADMIN).get("name"));
        assertNotNull(pharmacyService.getSummaryMetrics().get("totalMedicines"));

        Map<String, Object> rx = pharmacyService.createPrescription(Map.of(
                "patient_id", "PAT-1003", "items", List.of(Map.of("medicine_id", medId, "quantity", 2))
        ), DOCTOR_USER);
        String rxId = String.valueOf(rx.get("id"));
        assertEquals("cancelled", pharmacyService.cancelPrescription(rxId, "Changed plan", ADMIN).get("status"));
        assertThrows(ApiException.class, () -> pharmacyService.dispensePrescription(rxId, ADMIN));
    }

    @Test
    void billingAndAuthValidationBranches() {
        // Payment method label + masking branches
        for (String[] spec : List.of(
                new String[]{"debit_card", "4111222233334444"},
                new String[]{"net_banking", "9876543210"},
                new String[]{"insurance", "POL-1234"},
                new String[]{"wallet", "wal@pay"},
                new String[]{"cash", "cash-drawer"}
        )) {
            Map<String, Object> pm = billingService.addPaymentMethod(Map.of("method_type", spec[0], "account_number", spec[1]), PATIENT_USER);
            String pmId = String.valueOf(pm.get("id"));
            assertThrows(ApiException.class, () -> billingService.deletePaymentMethod(pmId, OTHER_PATIENT));
            assertEquals(true, billingService.deletePaymentMethod(pmId, PATIENT_USER).get("success"));
        }

        assertNotNull(billingService.getSummary().get("financials"));
        assertNotNull(billingService.getReceipt("INV-1001").get("hospital"));
        assertTrue(billingService.createRegistrationInvoice("").isEmpty());
        assertTrue(billingService.createRegistrationInvoice("PAT-MISSING").isEmpty());
        assertFalse(billingService.getAllInvoices(Map.of("from_date", "2020-01-01", "to_date", "2099-12-31", "search", "INV")).isEmpty());

        Map<String, Object> inv = billingService.createInvoice(Map.of(
                "patient_id", "PAT-1003",
                "items", List.of(Map.of("description", "Checkup", "quantity", 0, "unit_price", 100.0))
        ), ADMIN);
        String invId = String.valueOf(inv.get("id"));
        Map<String, Object> zeroPay = Map.of("amount", 0);
        Map<String, Object> hugePay = Map.of("amount", 9999);
        assertThrows(ApiException.class, () -> billingService.recordPayment(invId, zeroPay, ADMIN));
        assertThrows(ApiException.class, () -> billingService.recordPayment(invId, hugePay, ADMIN));
        assertEquals("partially_paid", billingService.recordPayment(invId, Map.of("amount", 50.0, "payment_method", "wallet"), ADMIN).get("status"));
        assertEquals("paid", billingService.recordPayment(invId, Map.of("amount", 55.0, "payment_method", "cash"), ADMIN).get("status"));
        Map<String, Object> extraPay = Map.of("amount", 1.0);
        assertThrows(ApiException.class, () -> billingService.recordPayment(invId, extraPay, ADMIN));

        // Auth validation branches
        assertThrows(ApiException.class, () -> authService.login("", ""));
        assertThrows(ApiException.class, () -> authService.login("missing@hospital.org", "bad"));
        assertThrows(ApiException.class, () -> authService.login("admin@hospital.org", "wrong"));
        assertThrows(ApiException.class, () -> authService.changePassword("USR-ADMIN", "wrong", "NewPass123!"));
        assertThrows(ApiException.class, () -> authService.changePassword("USR-ADMIN", "Admin123!", "123"));
        assertThrows(ApiException.class, () -> authService.loginWithBiometric("", ""));
        assertThrows(ApiException.class, () -> authService.loginWithBiometric("nobody@hospital.org", ""));

        Map<String, Object> badRoleReg = Map.of("email", "bad@x.org", "password", "123456", "name", "Bad", "role", "superadmin");
        assertThrows(ApiException.class, () -> authService.register(badRoleReg));

        // Verify requireLiveOtpDelivery=true error branch and restore flag
        ReflectionTestUtils.setField(authService, "requireLiveOtpDelivery", true);
        try {
            Map<String, Object> liveReq = Map.of("email", "livecheck@example.com");
            assertThrows(ApiException.class, () -> authService.sendOtp(liveReq));
        } finally {
            ReflectionTestUtils.setField(authService, "requireLiveOtpDelivery", false);
        }
    }

    @Test
    void labStaffPortalAndReportUploadFlow() throws Exception {
        // 1. Seeded lab staff logs in cleanly
        Map<String, Object> labLogin = authService.login("lab.tech@hospital.org", "LabStaff123!");
        String labToken = (String) labLogin.get("token");
        assertNotNull(labToken);
        @SuppressWarnings("unchecked")
        Map<String, Object> labUser = (Map<String, Object>) labLogin.get("user");
        assertEquals("lab_staff", labUser.get("role"));

        // 2. Lab staff has least-privilege read access (patients allowed, admin users denied)
        mockMvc.perform(get("/api/patients").header("Authorization", "Bearer " + labToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + labToken))
                .andExpect(status().isForbidden());

        // 3. Invalid fake PDF rejected (magic bytes mismatch)
        MockMultipartFile fakePdf = new MockMultipartFile(
                "file", "fake.pdf", "application/pdf", "NOT_A_PDF".getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/lab/orders/LBO-101/report")
                        .file(fakePdf)
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + labToken))
                .andExpect(status().isBadRequest());

        // 4. Valid PDF upload succeeds and attaches report metadata
        byte[] pdfBytes = "%PDF-1.4\n% Test Pathology Report\n".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile validPdf = new MockMultipartFile(
                "file", "../../blood_panel.pdf", "application/pdf", pdfBytes);
        mockMvc.perform(multipart("/api/lab/orders/LBO-101/report")
                        .file(validPdf)
                        .param("result_value", "Hb: 14.0 g/dL, WBC: 6.5 K/uL")
                        .param("notes", "Verified by lab staff")
                        .param("mark_completed", "true")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + labToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("completed"))
                .andExpect(jsonPath("$.data.report_file_name").value("blood_panel.pdf"));

        // 5. Patient owns LBO-101 so can download, cannot upload, and cannot download LBO-102
        mockMvc.perform(get("/api/lab/orders/LBO-101/report")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().contentType("application/pdf"))
                .andExpect(content().bytes(pdfBytes));

        mockMvc.perform(multipart("/api/lab/orders/LBO-101/report")
                        .file(validPdf)
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/lab/orders/LBO-102/report")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());

        // 6. Structured Labsmart pathology report without file succeeds & enriches demographics
        String structuredPayload = "{\"department\":\"BIOCHEMISTRY\",\"specimen\":\"Fasting Serum\",\"parameters\":[{\"group\":\"Lipid Profile\",\"name\":\"Total Cholesterol\",\"value\":\"228\",\"unit\":\"mg/dL\",\"reference_range\":\"< 200\",\"max\":200,\"flag\":\"H\"}]}";
        mockMvc.perform(multipart("/api/lab/orders/LBO-101/report")
                        .param("report_payload", structuredPayload)
                        .param("sample_collected_at", "2026-12-27 08:15")
                        .param("pathologist_name", "Dr. Arthur Vance, MD")
                        .param("report_interpretation", "Borderline elevated total cholesterol")
                        .param("mark_completed", "true")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + labToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("completed"))
                .andExpect(jsonPath("$.data.pathologist_name").value("Dr. Arthur Vance, MD"))
                .andExpect(jsonPath("$.data.patient_gender").value("Female"))
                .andExpect(jsonPath("$.data.report_file_name").value("blood_panel.pdf"));

        // 7. Invalid JSON payload or empty submission (no file and no payload) rejected
        mockMvc.perform(multipart("/api/lab/orders/LBO-101/report")
                        .param("report_payload", "{invalid-json")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + labToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(multipart("/api/lab/orders/LBO-101/report")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + labToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    void departmentFirstLoginPasswordFlowAndAdminStatus() throws Exception {
        String email = "firstlogin." + System.nanoTime() + "@hospital.org";
        mockMvc.perform(post("/api/admin/users")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"TempInit123!\",\"name\":\"Dr First Login\",\"role\":\"doctor\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.must_change_password").value(1));

        Map<String, Object> loginRes = authService.login(email, "TempInit123!");
        assertEquals(true, loginRes.get("must_change_password"));
        String docToken = (String) loginRes.get("token");

        mockMvc.perform(post("/api/auth/change-password")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + docToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"oldPassword\":\"TempInit123!\",\"newPassword\":\"BrandNewPass99!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.must_change_password").value(0))
                .andExpect(jsonPath("$.user.password_changed_at").isNotEmpty());

        Map<String, Object> userRow = adminService.getUsers().stream()
                .filter(u -> email.equals(u.get("email")))
                .findFirst().orElseThrow();
        assertEquals(0, ((Number) userRow.get("must_change_password")).intValue());
        assertNotNull(userRow.get("password_changed_at"));
        assertFalse(userRow.containsKey("password_hash"));

        mockMvc.perform(post("/api/admin/users/" + userRow.get("id") + "/reset-password")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.temp_password").isNotEmpty())
                .andExpect(jsonPath("$.user.must_change_password").value(1));

        // Public self-registration must block all department/admin roles (admin-only creation)
        for (String blockedRole : List.of("admin", "doctor", "staff", "lab_staff", "pharmacist", "accountant")) {
            mockMvc.perform(post("/api/auth/register")
                            .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"email\":\"self." + blockedRole + "." + System.nanoTime() + "@hospital.org\",\"password\":\"Pass123!\",\"name\":\"Blocked User\",\"role\":\"" + blockedRole + "\"}"))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void patientOtpLoginByUniqueIdMobileAndEmail() throws Exception {
        // Walk-in patient registered by doctor/nurse (no portal user yet)
        Map<String, Object> walkIn = patientService.create(Map.of(
                "first_name", "Aarav",
                "last_name", "Mehta",
                "date_of_birth", "1994-03-10",
                "gender", "Male",
                "phone", "+919876501234",
                "email", "aarav.otp." + System.nanoTime() + "@example.com"
        ), ADMIN);
        String uniqueId = (String) walkIn.get("id");

        // Request OTP using Unique Patient ID
        Map<String, Object> sent = authService.sendOtp(Map.of("identifier", uniqueId, "purpose", "login"));
        assertEquals(uniqueId, sent.get("patientId"));
        String code = (String) sent.get("code");
        assertNotNull(code);

        // Verify OTP using Unique Patient ID -> auto-creates linked patient login
        mockMvc.perform(post("/api/auth/otp/verify")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"identifier\":\"" + uniqueId + "\",\"code\":\"" + code + "\",\"purpose\":\"login\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("patient"))
                .andExpect(jsonPath("$.user.name").value("Aarav Mehta"));
    }

    @Test
    void pharmacyBoxDetailsAndBillingReceiptFlow() throws Exception {
        // 1. Admin adds medicine with box details -> auto-computes total stock & unit price
        String createBody = "{\"name\":\"Boxed Amox Test\",\"generic_name\":\"Amoxicillin\",\"manufacturer\":\"Apex Pharma\",\"category\":\"Antibiotics\",\"dosage_form\":\"Capsule\",\"batch_number\":\"BTH-991\",\"rack_location\":\"Rack A • Box 4\",\"box_count\":5,\"units_per_box\":100,\"box_price\":120.0,\"reorder_level\":150,\"expiry_date\":\"2028-09-30\"}";
        String medRes = mockMvc.perform(post("/api/pharmacy/medicines")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.stock_quantity").value(500))
                .andExpect(jsonPath("$.data.unit_price").value(1.2))
                .andExpect(jsonPath("$.data.rack_location").value("Rack A • Box 4"))
                .andReturn().getResponse().getContentAsString();
        @SuppressWarnings("unchecked")
        String medId = String.valueOf(((Map<String, Object>) objectMapper.readValue(medRes, Map.class).get("data")).get("id"));

        // 2. Billing 2 boxes deducts 200 units (500 -> 300), applies 10% discount + 5% tax
        String billBody = "{\"patient_id\":\"PAT-1001\",\"discount_percent\":10,\"tax_percent\":5,\"payment_method\":\"upi\",\"items\":[{\"medicine_id\":\"" + medId + "\",\"sale_mode\":\"box\",\"quantity\":2}]}";
        String billRes = mockMvc.perform(post("/api/pharmacy/bills")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(billBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.subtotal").value(240.0))
                .andExpect(jsonPath("$.data.discount_amount").value(24.0))
                .andExpect(jsonPath("$.data.tax_amount").value(10.8))
                .andExpect(jsonPath("$.data.total_amount").value(226.8))
                .andExpect(jsonPath("$.data.payment_status").value("paid"))
                .andReturn().getResponse().getContentAsString();
        @SuppressWarnings("unchecked")
        String billId = String.valueOf(((Map<String, Object>) objectMapper.readValue(billRes, Map.class).get("data")).get("id"));

        // Verify stock reduced to 300 units (3 boxes)
        mockMvc.perform(get("/api/pharmacy/medicines/" + medId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stock_quantity").value(300))
                .andExpect(jsonPath("$.data.box_count").value(3));

        // Verify receipt retrieval succeeds for owning patient and fails for other patient
        mockMvc.perform(get("/api/pharmacy/bills/" + billId)
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].batch_number").value("BTH-991"));

        // 3. Selling more than available stock (4 boxes = 400 > 300) returns 400 & preserves stock
        String tooManyBody = "{\"patient_id\":\"WALK-IN\",\"customer_name\":\"Walk In\",\"items\":[{\"medicine_id\":\"" + medId + "\",\"sale_mode\":\"box\",\"quantity\":4}]}";
        mockMvc.perform(post("/api/pharmacy/bills")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(tooManyBody))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/pharmacy/medicines/" + medId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stock_quantity").value(300));

        // 4. Dedicated Pharmacist account logs in, accesses pharmacy/patients, blocked from admin
        Map<String, Object> pharmLogin = authService.login("pharmacist@hospital.org", "Pharmacist123!");
        String pharmToken = String.valueOf(pharmLogin.get("token"));
        mockMvc.perform(get("/api/patients").header("Authorization", "Bearer " + pharmToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/pharmacy/bills/" + billId).header("Authorization", "Bearer " + pharmToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/users").header("Authorization", "Bearer " + pharmToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void phase2SecurityAndIntegrityRegressions() throws Exception {
        // 1. IDOR: patient cannot read/reschedule/cancel another patient's appointment (APT-1002 belongs to PAT-1003)
        mockMvc.perform(get("/api/appointments/APT-1002").header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/appointments/APT-1002/reschedule")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + patientToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"appointment_date\":\"2026-12-30\",\"time_slot\":\"10:00 AM - 10:30 AM\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/appointments/APT-1002")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());

        // 2. IDOR: patient cannot read another patient's receipt (INV-1002 belongs to PAT-1002) or prescription (RX-1002)
        mockMvc.perform(get("/api/billing/invoices/INV-1002/receipt").header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/pharmacy/prescriptions/RX-1002").header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());

        // 3. Unsigned biometric account takeover rejected with 501
        mockMvc.perform(post("/api/auth/biometric/login")
                        .cookie(csrfCookie).header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@hospital.org\",\"credentialId\":\"fp-cred-admin\"}"))
                .andExpect(status().isNotImplemented());

        // 4. Invalid appointment transition: cancelled cannot jump back to completed
        Map<String, Object> createdApt = appointmentService.create(Map.of(
                "patient_id", "PAT-1001",
                "doctor_id", "DOC-HAYES",
                "appointment_date", "2026-12-29",
                "time_slot", "03:00 PM - 03:30 PM"
        ), ADMIN);
        String aptId = String.valueOf(createdApt.get("id"));
        appointmentService.cancel(aptId, "Patient requested", ADMIN);
        assertThrows(ApiException.class, () -> appointmentService.updateStatus(aptId, "completed", Map.of(), ADMIN));

        // 5. Pharmacy cannot dispense expired medicine & preserves stock
        Map<String, Object> expiredMed = pharmacyService.createMedicine(Map.of(
                "name", "Expired Test Tab",
                "category", "General",
                "stock_quantity", 50,
                "unit_price", 2.0,
                "expiry_date", "2020-01-01"
        ), ADMIN);
        String expiredMedId = String.valueOf(expiredMed.get("id"));
        Map<String, Object> expiredRx = pharmacyService.createPrescription(Map.of(
                "patient_id", "PAT-1001",
                "diagnosis", "Test",
                "items", List.of(Map.of("medicine_id", expiredMedId, "quantity", 5))
        ), ADMIN);
        String expiredRxId = String.valueOf(expiredRx.get("id"));
        assertThrows(ApiException.class, () -> pharmacyService.dispensePrescription(expiredRxId, ADMIN));
        assertEquals(50, ((Number) pharmacyService.getMedicineById(expiredMedId).get("stock_quantity")).intValue());

        // 6. Vitals serialization escapes quotes/backslashes/newlines as valid JSON
        Map<String, Object> rec = patientService.addMedicalRecord("PAT-1001", Map.of(
                "diagnosis", "JSON Escape Test",
                "vitals", Map.of("note", "Line1\nLine2 \"quoted\" \\slash")
        ), ADMIN);
        Map<?, ?> parsed = objectMapper.readValue(String.valueOf(rec.get("vitals")), Map.class);
        assertEquals("Line1\nLine2 \"quoted\" \\slash", parsed.get("note"));
    }
}
