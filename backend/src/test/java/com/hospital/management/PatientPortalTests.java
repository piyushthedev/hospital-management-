package com.hospital.management;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import com.hospital.management.service.AppointmentService;
import com.hospital.management.service.AuthService;
import com.hospital.management.service.LabService;
import com.hospital.management.service.PatientService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.ActiveProfiles;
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
class PatientPortalTests {

    @Autowired private WebApplicationContext context;
    @Autowired private AuthService authService;
    @Autowired private LabService labService;
    @Autowired private AppointmentService appointmentService;
    @Autowired private PatientService patientService;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper objectMapper;

    private MockMvc mockMvc;
    private Cookie csrfCookie;
    private String patientToken;
    private String adminToken;
    private String doctorToken;

    private static final AuthUser ADMIN = new AuthUser("USR-ADMIN", "admin@hospital.org", "Dr. Arthur Vance", "admin");

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();

        adminToken = (String) authService.login("admin@hospital.org", "Admin123!").get("token");
        doctorToken = (String) authService.login("doctor.chen@hospital.org", "Doctor123!").get("token");
        patientToken = (String) authService.login("patient.doe@hospital.org", "Patient123!").get("token");

        MvcResult healthRes = mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andReturn();
        csrfCookie = healthRes.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(csrfCookie);
    }

    @Test
    void enforcesRoleIsolationForPatientPortal() throws Exception {
        mockMvc.perform(get("/api/patient-portal/dashboard"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/patient-portal/dashboard")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/patient-portal/doctors")
                        .header("Authorization", "Bearer " + doctorToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/patient-portal/billing")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @SuppressWarnings("unchecked")
    void dashboardAndDoctorsExcludePrivateStaffFieldsAndSlotPii() throws Exception {
        MvcResult dashRes = mockMvc.perform(get("/api/patient-portal/dashboard")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.patient.id").value("PAT-1001"))
                .andExpect(jsonPath("$.data.hospital.name").exists())
                .andExpect(jsonPath("$.data.billing_summary.gateway_configured").value(false))
                .andReturn();
        Map<String, Object> dash = objectMapper.readValue(dashRes.getResponse().getContentAsString(), Map.class);
        assertNotNull(((Map<String, Object>) dash.get("data")).get("billing_summary"));

        MvcResult docRes = mockMvc.perform(get("/api/patient-portal/doctors")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andReturn();
        Map<String, Object> docBody = objectMapper.readValue(docRes.getResponse().getContentAsString(), Map.class);
        List<Map<String, Object>> docs = (List<Map<String, Object>>) docBody.get("data");
        assertFalse(docs.isEmpty());
        Map<String, Object> firstDoc = docs.get(0);
        assertFalse(firstDoc.containsKey("email"));
        assertFalse(firstDoc.containsKey("phone"));
        assertFalse(firstDoc.containsKey("user_id"));
        assertFalse(firstDoc.containsKey("license_number"));

        String doctorId = String.valueOf(firstDoc.get("id"));
        appointmentService.create(Map.of(
                "patient_id", "PAT-1003",
                "doctor_id", doctorId,
                "appointment_date", "2027-08-20",
                "time_slot", "09:00 AM - 09:30 AM",
                "reason", "Private checkup"
        ), ADMIN);

        MvcResult slotRes = mockMvc.perform(get("/api/patient-portal/doctors/" + doctorId + "/slots")
                        .param("date", "2027-08-20")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andReturn();
        Map<String, Object> slotBody = objectMapper.readValue(slotRes.getResponse().getContentAsString(), Map.class);
        List<Map<String, Object>> slots = (List<Map<String, Object>>) ((Map<String, Object>) slotBody.get("data")).get("slots");
        assertNotNull(slots);
        assertFalse(slots.isEmpty());
        for (Map<String, Object> slot : slots) {
            assertTrue(slot.containsKey("time_slot"));
            assertTrue(slot.containsKey("available"));
            assertFalse(slot.containsKey("appointment"));
            assertFalse(slot.containsKey("patient_name"));
        }
        Map<String, Object> booked = slots.stream()
                .filter(s -> "09:00 AM - 09:30 AM".equals(s.get("time_slot")))
                .findFirst().orElseThrow();
        assertEquals(false, booked.get("available"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void unverifiedLabReportsAreRedactedAndBlockedUntilPublished() throws Exception {
        Map<String, Object> created = labService.createOrder(Map.of(
                "patient_id", "PAT-1001",
                "test_id", "LAB-CBC",
                "notes", "Internal draft prep note"
        ), ADMIN);
        String orderId = String.valueOf(created.get("id"));

        MockMultipartFile file = new MockMultipartFile(
                "file", "draft-cbc.txt", "text/plain",
                "SENSITIVE DRAFT VALUE".getBytes(StandardCharsets.UTF_8)
        );
        labService.uploadReportFile(
                orderId, file, "Hb 8.1 g/dL (DRAFT)", "Pending pathologist review",
                "{\"results\":[]}", "2027-01-10 08:00:00", "", "Unverified note",
                false, ADMIN
        );

        MvcResult listRes = mockMvc.perform(get("/api/patient-portal/lab-reports")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andReturn();
        List<Map<String, Object>> reports = (List<Map<String, Object>>) objectMapper
                .readValue(listRes.getResponse().getContentAsString(), Map.class).get("data");
        Map<String, Object> draft = reports.stream().filter(r -> orderId.equals(r.get("id"))).findFirst().orElseThrow();
        assertEquals(false, draft.get("is_published"));
        assertNull(draft.get("result_value"));
        assertNull(draft.get("report_payload"));
        assertNull(draft.get("report_file_name"));
        assertNull(draft.get("report_interpretation"));
        assertNull(draft.get("notes"));

        // Direct API endpoint must also redact draft report for patient
        mockMvc.perform(get("/api/lab/orders/" + orderId)
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result_value").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.data.report_file_name").value(org.hamcrest.Matchers.nullValue()));

        // File download must be blocked for patient before publication, allowed for admin
        mockMvc.perform(get("/api/lab/orders/" + orderId + "/report")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/lab/orders/" + orderId + "/report")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());

        // After verification & publication, patient can view and download
        labService.updateOrderStatus(orderId, "completed", Map.of(), ADMIN);
        mockMvc.perform(get("/api/lab/orders/" + orderId + "/report")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk());
    }

    @Test
    @SuppressWarnings("unchecked")
    void billingNotificationsComplaintsContactAndPreferencesWorkWithOwnership() throws Exception {
        // Billing never simulates configured gateway
        mockMvc.perform(get("/api/patient-portal/billing")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.summary.gateway_configured").value(false))
                .andExpect(jsonPath("$.data.summary.by_category.consultation").exists());

        // Idempotent notifications sync
        MvcResult n1 = mockMvc.perform(get("/api/patient-portal/notifications")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andReturn();
        MvcResult n2 = mockMvc.perform(get("/api/patient-portal/notifications")
                        .header("Authorization", "Bearer " + patientToken))
                .andExpect(status().isOk())
                .andReturn();
        List<Map<String, Object>> list1 = (List<Map<String, Object>>) objectMapper.readValue(n1.getResponse().getContentAsString(), Map.class).get("data");
        List<Map<String, Object>> list2 = (List<Map<String, Object>>) objectMapper.readValue(n2.getResponse().getContentAsString(), Map.class).get("data");
        assertEquals(list1.size(), list2.size());
        assertFalse(list1.isEmpty());
        String notifId = String.valueOf(list1.get(0).get("id"));

        mockMvc.perform(put("/api/patient-portal/notifications/" + notifId + "/read")
                        .header("Authorization", "Bearer " + patientToken)
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.is_read").value(1));

        // Submit support request / complaint
        mockMvc.perform(post("/api/patient-portal/complaints")
                        .header("Authorization", "Bearer " + patientToken)
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"category\":\"identity_change\",\"subject\":\"DOB typo\",\"description\":\"Requesting ID verification\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("open"));

        // Self-contact update protects verified clinical & identity fields
        Map<String, Object> before = patientService.getById("PAT-1001");
        mockMvc.perform(put("/api/patient-portal/contact")
                        .header("Authorization", "Bearer " + patientToken)
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\":\"+1-555-999-0001\",\"address\":\"42 Ocean Way\",\"blood_group\":\"AB-\",\"allergies\":\"NONE\",\"date_of_birth\":\"1999-09-09\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.phone").value("+1-555-999-0001"))
                .andExpect(jsonPath("$.data.address").value("42 Ocean Way"))
                .andExpect(jsonPath("$.data.blood_group").value(before.get("blood_group")))
                .andExpect(jsonPath("$.data.date_of_birth").value(before.get("date_of_birth")));

        // Preferences persist
        mockMvc.perform(put("/api/patient-portal/preferences")
                        .header("Authorization", "Bearer " + patientToken)
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sms_notifications\":false,\"share_records_research\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sms_notifications").value(0))
                .andExpect(jsonPath("$.data.share_records_research").value(1));

        // Cross-patient notification mark-read blocked
        jdbc.update("""
                INSERT INTO patient_notifications (id, patient_id, category, title, message, ref_type, ref_id, is_read, created_at)
                VALUES ('NTF-OTHER-TEST', 'PAT-1003', 'general', 'Private', 'Belongs to PAT-1003', 'test', '1', 0, '2027-01-01 00:00:00')
                """);
        mockMvc.perform(put("/api/patient-portal/notifications/NTF-OTHER-TEST/read")
                        .header("Authorization", "Bearer " + patientToken)
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfCookie.getValue()))
                .andExpect(status().isForbidden());

        // Completed appointment cannot be rescheduled
        Map<String, Object> apt = appointmentService.create(Map.of(
                "patient_id", "PAT-1001",
                "doctor_id", "DOC-CHEN",
                "appointment_date", "2027-08-21",
                "time_slot", "11:00 AM - 11:30 AM",
                "reason", "Policy check"
        ), ADMIN);
        String aptId = String.valueOf(apt.get("id"));
        appointmentService.updateStatus(aptId, "completed", Map.of(), ADMIN);
        assertThrows(ApiException.class, () -> appointmentService.reschedule(aptId,
                Map.of("appointment_date", "2027-08-25", "time_slot", "11:00 AM - 11:30 AM"), ADMIN));
    }
}
