package com.hospital.management.config;

import com.hospital.management.security.ScryptUtil;
import com.hospital.management.service.HelperUtil;
import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Initializes PostgreSQL / H2 database schema for all 10 hospital domain modules
 * and seeds baseline catalog data if empty.
 */
@Component
public class DatabaseInitializer {

    private final JdbcTemplate jdbc;

    public DatabaseInitializer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    public void init() {
        migrateLegacySpringTablesIfPresent();
        createSchema();
        seedInitialData();
    }

    private void migrateLegacySpringTablesIfPresent() {
        List<Map<String, Object>> cols = jdbc.queryForList("""
                SELECT data_type FROM information_schema.columns
                WHERE LOWER(table_name) = 'patients' AND LOWER(column_name) = 'id'
                """);
        if (!cols.isEmpty()) {
            String dt = String.valueOf(cols.get(0).get("data_type")).toLowerCase();
            if (dt.contains("int")) {
                List<Map<String, Object>> legacyPatients = jdbc.queryForList("SELECT * FROM patients");
                List<Map<String, Object>> legacyDoctors = jdbc.queryForList("SELECT * FROM doctors");

                jdbc.execute("DROP TABLE IF EXISTS appointments CASCADE");
                jdbc.execute("DROP TABLE IF EXISTS patients CASCADE");
                jdbc.execute("DROP TABLE IF EXISTS doctors CASCADE");

                createSchema();

                for (Map<String, Object> p : legacyPatients) {
                    String fullName = HelperUtil.str(p, "name", "Legacy Patient");
                    String[] parts = fullName.trim().split("\\s+", 2);
                    String fname = parts.length > 0 ? parts[0] : fullName;
                    String lname = parts.length > 1 ? parts[1] : "Patient";
                    String pid = "PAT-LEG-" + p.get("id");
                    jdbc.update("""
                            INSERT INTO patients (id, first_name, last_name, name, date_of_birth, gender, phone, address, status, created_at)
                            VALUES (?, ?, ?, ?, '1996-01-01', ?, ?, ?, 'outpatient', ?)
                            """,
                            pid, fname, lname, fullName,
                            HelperUtil.str(p, "gender", "Other"),
                            HelperUtil.str(p, "phone", ""),
                            HelperUtil.str(p, "address", ""),
                            HelperUtil.nowUtc()
                    );
                }

                for (Map<String, Object> d : legacyDoctors) {
                    String did = "DOC-LEG-" + d.get("id");
                    jdbc.update("""
                            INSERT INTO doctors (id, name, email, phone, department_id, department_name, specialization, license_number, consultation_fee, availability_status, created_at)
                            VALUES (?, ?, ?, ?, 'DEP-CARDIO', 'Cardiology', ?, ?, ?, 'available', ?)
                            """,
                            did,
                            HelperUtil.str(d, "name", "Doctor"),
                            HelperUtil.str(d, "email", ""),
                            HelperUtil.str(d, "phone", ""),
                            HelperUtil.str(d, "specialization", "Cardiology"),
                            "MED-LEG-" + d.get("id"),
                            HelperUtil.toDouble(d.get("consultation_fee"), 50.0),
                            HelperUtil.nowUtc()
                    );
                }
            }
        }
    }

    private void createSchema() {
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS users (
                  id VARCHAR(128) PRIMARY KEY,
                  email VARCHAR(255) UNIQUE NOT NULL,
                  password_hash TEXT NOT NULL,
                  name VARCHAR(255) NOT NULL,
                  role VARCHAR(64) NOT NULL,
                  phone VARCHAR(64),
                  avatar TEXT,
                  is_active INTEGER DEFAULT 1,
                  created_at VARCHAR(64),
                  updated_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS departments (
                  id VARCHAR(128) PRIMARY KEY,
                  name VARCHAR(255) NOT NULL,
                  code VARCHAR(64) UNIQUE NOT NULL,
                  description TEXT,
                  head_doctor_id VARCHAR(128),
                  head_doctor_name VARCHAR(255),
                  floor VARCHAR(128),
                  phone_extension VARCHAR(64),
                  capacity INTEGER DEFAULT 20,
                  status VARCHAR(64) DEFAULT 'active',
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS doctors (
                  id VARCHAR(128) PRIMARY KEY,
                  user_id VARCHAR(128),
                  name VARCHAR(255) NOT NULL,
                  email VARCHAR(255) NOT NULL,
                  phone VARCHAR(64),
                  department_id VARCHAR(128) NOT NULL,
                  department_name VARCHAR(255),
                  specialization VARCHAR(255) NOT NULL,
                  license_number VARCHAR(128) UNIQUE NOT NULL,
                  qualification TEXT,
                  experience_years INTEGER DEFAULT 0,
                  consultation_fee DOUBLE PRECISION DEFAULT 50.0,
                  availability_status VARCHAR(64) DEFAULT 'available',
                  schedule_days VARCHAR(255) DEFAULT 'Mon,Tue,Wed,Thu,Fri',
                  shift_hours VARCHAR(128) DEFAULT '09:00 - 17:00',
                  room_number VARCHAR(128),
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS beds (
                  id VARCHAR(128) PRIMARY KEY,
                  room_number VARCHAR(64) NOT NULL,
                  bed_number VARCHAR(64) NOT NULL,
                  department_id VARCHAR(128),
                  department_name VARCHAR(255),
                  ward_type VARCHAR(64) NOT NULL,
                  status VARCHAR(64) DEFAULT 'available',
                  daily_rate DOUBLE PRECISION DEFAULT 150.0,
                  current_patient_id VARCHAR(128),
                  current_patient_name VARCHAR(255),
                  admitted_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS patients (
                  id VARCHAR(128) PRIMARY KEY,
                  user_id VARCHAR(128),
                  first_name VARCHAR(128) NOT NULL,
                  last_name VARCHAR(128) NOT NULL,
                  name VARCHAR(255) NOT NULL,
                  date_of_birth VARCHAR(64) NOT NULL,
                  gender VARCHAR(32) NOT NULL,
                  blood_group VARCHAR(16),
                  phone VARCHAR(64) NOT NULL,
                  email VARCHAR(255),
                  address TEXT,
                  emergency_contact_name VARCHAR(255),
                  emergency_contact_phone VARCHAR(64),
                  insurance_provider VARCHAR(255),
                  insurance_policy_number VARCHAR(128),
                  status VARCHAR(64) DEFAULT 'outpatient',
                  bed_id VARCHAR(128),
                  allergies TEXT,
                  chronic_conditions TEXT,
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS patient_admissions (
                  id VARCHAR(128) PRIMARY KEY,
                  patient_id VARCHAR(128) NOT NULL,
                  bed_id VARCHAR(128) NOT NULL,
                  admission_date VARCHAR(64) NOT NULL,
                  discharge_date VARCHAR(64),
                  reason TEXT,
                  doctor_id VARCHAR(128),
                  status VARCHAR(64) DEFAULT 'admitted',
                  notes TEXT,
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS medical_records (
                  id VARCHAR(128) PRIMARY KEY,
                  patient_id VARCHAR(128) NOT NULL,
                  doctor_id VARCHAR(128),
                  doctor_name VARCHAR(255),
                  appointment_id VARCHAR(128),
                  record_type VARCHAR(64) NOT NULL,
                  diagnosis TEXT,
                  prescription TEXT,
                  symptoms TEXT,
                  vitals TEXT,
                  notes TEXT,
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS appointments (
                  id VARCHAR(128) PRIMARY KEY,
                  patient_id VARCHAR(128) NOT NULL,
                  patient_name VARCHAR(255) NOT NULL,
                  doctor_id VARCHAR(128) NOT NULL,
                  doctor_name VARCHAR(255) NOT NULL,
                  department_id VARCHAR(128) NOT NULL,
                  department_name VARCHAR(255),
                  appointment_date VARCHAR(64) NOT NULL,
                  time_slot VARCHAR(64) NOT NULL,
                  reason TEXT,
                  type VARCHAR(64) DEFAULT 'general_checkup',
                  status VARCHAR(64) DEFAULT 'scheduled',
                  notes TEXT,
                  prescription_notes TEXT,
                  created_at VARCHAR(64),
                  updated_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS staff (
                  id VARCHAR(128) PRIMARY KEY,
                  user_id VARCHAR(128),
                  name VARCHAR(255) NOT NULL,
                  email VARCHAR(255) NOT NULL,
                  phone VARCHAR(64),
                  role VARCHAR(64) NOT NULL,
                  department_id VARCHAR(128),
                  department_name VARCHAR(255),
                  shift VARCHAR(64) DEFAULT 'morning',
                  status VARCHAR(64) DEFAULT 'active',
                  joining_date VARCHAR(64),
                  salary DOUBLE PRECISION DEFAULT 0.0,
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS invoices (
                  id VARCHAR(128) PRIMARY KEY,
                  patient_id VARCHAR(128) NOT NULL,
                  patient_name VARCHAR(255) NOT NULL,
                  appointment_id VARCHAR(128),
                  issue_date VARCHAR(64) NOT NULL,
                  due_date VARCHAR(64) NOT NULL,
                  subtotal DOUBLE PRECISION NOT NULL DEFAULT 0.0,
                  tax_amount DOUBLE PRECISION NOT NULL DEFAULT 0.0,
                  discount_amount DOUBLE PRECISION NOT NULL DEFAULT 0.0,
                  total_amount DOUBLE PRECISION NOT NULL DEFAULT 0.0,
                  paid_amount DOUBLE PRECISION NOT NULL DEFAULT 0.0,
                  status VARCHAR(64) DEFAULT 'unpaid',
                  notes TEXT,
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS invoice_items (
                  id VARCHAR(128) PRIMARY KEY,
                  invoice_id VARCHAR(128) NOT NULL,
                  description TEXT NOT NULL,
                  item_type VARCHAR(64) NOT NULL,
                  quantity INTEGER DEFAULT 1,
                  unit_price DOUBLE PRECISION NOT NULL,
                  total_price DOUBLE PRECISION NOT NULL
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS payments (
                  id VARCHAR(128) PRIMARY KEY,
                  invoice_id VARCHAR(128) NOT NULL,
                  amount DOUBLE PRECISION NOT NULL,
                  payment_method VARCHAR(64) NOT NULL,
                  reference_number VARCHAR(128),
                  notes TEXT,
                  payment_date VARCHAR(64) NOT NULL,
                  processed_by VARCHAR(255),
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS audit_logs (
                  id VARCHAR(128) PRIMARY KEY,
                  user_id VARCHAR(128),
                  user_name VARCHAR(255),
                  user_role VARCHAR(64),
                  action VARCHAR(128) NOT NULL,
                  module VARCHAR(64) NOT NULL,
                  details TEXT,
                  ip_address VARCHAR(64),
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS hospital_settings (
                  "key" VARCHAR(128) PRIMARY KEY,
                  "value" TEXT NOT NULL,
                  description TEXT
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS lab_tests (
                  id VARCHAR(128) PRIMARY KEY,
                  name VARCHAR(255) NOT NULL,
                  code VARCHAR(64) UNIQUE NOT NULL,
                  category VARCHAR(128) NOT NULL,
                  price DOUBLE PRECISION NOT NULL,
                  normal_range TEXT,
                  sample_type VARCHAR(128),
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS lab_orders (
                  id VARCHAR(128) PRIMARY KEY,
                  patient_id VARCHAR(128) NOT NULL,
                  patient_name VARCHAR(255) NOT NULL,
                  doctor_id VARCHAR(128),
                  doctor_name VARCHAR(255),
                  test_id VARCHAR(128) NOT NULL,
                  test_name VARCHAR(255) NOT NULL,
                  status VARCHAR(64) DEFAULT 'ordered',
                  result_value TEXT,
                  normal_range TEXT,
                  notes TEXT,
                  ordered_at VARCHAR(64),
                  completed_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS medicines (
                  id VARCHAR(128) PRIMARY KEY,
                  name VARCHAR(255) NOT NULL,
                  generic_name VARCHAR(255),
                  category VARCHAR(128) NOT NULL,
                  dosage_form VARCHAR(128) NOT NULL,
                  unit_price DOUBLE PRECISION NOT NULL,
                  stock_quantity INTEGER NOT NULL DEFAULT 0,
                  reorder_level INTEGER NOT NULL DEFAULT 20,
                  expiry_date VARCHAR(64),
                  status VARCHAR(64) DEFAULT 'in_stock',
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS prescriptions (
                  id VARCHAR(128) PRIMARY KEY,
                  patient_id VARCHAR(128) NOT NULL,
                  patient_name VARCHAR(255) NOT NULL,
                  doctor_id VARCHAR(128) NOT NULL,
                  doctor_name VARCHAR(255) NOT NULL,
                  appointment_id VARCHAR(128),
                  diagnosis TEXT,
                  status VARCHAR(64) DEFAULT 'pending',
                  dispensed_by VARCHAR(255),
                  dispensed_at VARCHAR(64),
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS prescription_items (
                  id VARCHAR(128) PRIMARY KEY,
                  prescription_id VARCHAR(128) NOT NULL,
                  medicine_id VARCHAR(128) NOT NULL,
                  medicine_name VARCHAR(255) NOT NULL,
                  dosage VARCHAR(128) NOT NULL,
                  frequency VARCHAR(128) NOT NULL,
                  duration_days INTEGER NOT NULL,
                  quantity INTEGER NOT NULL,
                  unit_price DOUBLE PRECISION NOT NULL,
                  dispensed_quantity INTEGER DEFAULT 0
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS otp_codes (
                  id VARCHAR(128) PRIMARY KEY,
                  email VARCHAR(255) NOT NULL,
                  phone VARCHAR(64),
                  code VARCHAR(16) NOT NULL,
                  purpose VARCHAR(64) NOT NULL,
                  expires_at VARCHAR(64) NOT NULL,
                  consumed INTEGER DEFAULT 0,
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS biometric_credentials (
                  id VARCHAR(128) PRIMARY KEY,
                  user_id VARCHAR(128) NOT NULL,
                  credential_id VARCHAR(255) UNIQUE NOT NULL,
                  device_name VARCHAR(255) DEFAULT 'Touch ID / Fingerprint Sensor',
                  public_key TEXT,
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS payment_methods (
                  id VARCHAR(128) PRIMARY KEY,
                  user_id VARCHAR(128),
                  method_type VARCHAR(64) NOT NULL,
                  label VARCHAR(255) NOT NULL,
                  provider VARCHAR(128),
                  masked_account VARCHAR(128) NOT NULL,
                  expiry VARCHAR(32),
                  is_default INTEGER DEFAULT 0,
                  status VARCHAR(32) DEFAULT 'active',
                  created_at VARCHAR(64)
                )""");
    }

    private void seedInitialData() {
        seedDefaultPaymentMethods();
        Long userCount = jdbc.queryForObject("SELECT COUNT(*) FROM users", Long.class);
        if (userCount != null && userCount > 0) {
            return;
        }

        String now = HelperUtil.nowUtc();
        String today = HelperUtil.todayUtc();

        String adminHash = ScryptUtil.hashPassword("Admin123!");
        String docHash = ScryptUtil.hashPassword("Doctor123!");
        String staffHash = ScryptUtil.hashPassword("Staff123!");
        String patHash = ScryptUtil.hashPassword("Patient123!");
        String acctHash = ScryptUtil.hashPassword("Finance123!");

        insertUser("USR-ADMIN", "admin@hospital.org", adminHash, "Dr. Arthur Vance (Hospital Director)", "admin", "+1 (555) 100-0001", now);
        insertUser("USR-DOC1", "doctor.chen@hospital.org", docHash, "Dr. Emily Chen, MD", "doctor", "+1 (555) 100-0002", now);
        insertUser("USR-DOC2", "doctor.marcus@hospital.org", docHash, "Dr. Marcus Reynolds, MD", "doctor", "+1 (555) 100-0003", now);
        insertUser("USR-DOC3", "doctor.sarah@hospital.org", docHash, "Dr. Sarah Jenkins, MD", "doctor", "+1 (555) 100-0004", now);
        insertUser("USR-STAFF1", "staff.nurse@hospital.org", staffHash, "Nurse Clara Barton", "staff", "+1 (555) 100-0005", now);
        insertUser("USR-STAFF2", "reception@hospital.org", staffHash, "James Wilson (Reception)", "staff", "+1 (555) 100-0006", now);
        insertUser("USR-ACCT", "accountant@hospital.org", acctHash, "Patricia Mills (Billing)", "accountant", "+1 (555) 100-0007", now);
        insertUser("USR-PAT1", "patient.doe@hospital.org", patHash, "Eleanor Vance", "patient", "+1 (555) 200-0001", now);

        insertDept("DEP-CARDIO", "Cardiology", "CARD", "Comprehensive heart and cardiovascular disease treatment and surgery", "DOC-CHEN", "Dr. Emily Chen, MD", "3rd Floor - Wing A", "Ext 301", 30, now);
        insertDept("DEP-NEURO", "Neurology", "NEUR", "Advanced brain, spine and central nervous system disorders care", "DOC-MARCUS", "Dr. Marcus Reynolds, MD", "4th Floor - Wing B", "Ext 401", 25, now);
        insertDept("DEP-PEDIA", "Pediatrics", "PEDI", "Specialized medical care and wellness for infants, children and teens", "DOC-SARAH", "Dr. Sarah Jenkins, MD", "2nd Floor - Wing C", "Ext 201", 35, now);
        insertDept("DEP-ORTHO", "Orthopedics", "ORTH", "Bone, joint, ligament, and musculoskeletal reconstruction surgery", null, "Dr. David Kim", "1st Floor - Wing B", "Ext 105", 20, now);
        insertDept("DEP-EMERG", "Emergency & Trauma", "EMRG", "24/7 Level 1 Emergency care, trauma triage and rapid resuscitation", null, "Dr. Robert Rivera", "Ground Floor", "Ext 911", 40, now);
        insertDept("DEP-GENMED", "General Internal Medicine", "GMED", "Adult primary care, chronic disease management, and wellness", null, "Dr. Laura Hayes", "1st Floor - Wing A", "Ext 101", 30, now);

        insertDoc("DOC-CHEN", "USR-DOC1", "Dr. Emily Chen, MD", "doctor.chen@hospital.org", "+1 (555) 100-0002", "DEP-CARDIO", "Cardiology", "Interventional Cardiology", "MED-LIC-88219", "MD, FACC, Harvard Medical School", 14, 150.0, "available", "Mon,Tue,Wed,Thu,Fri", "08:00 - 16:00", "Suite 302", now);
        insertDoc("DOC-MARCUS", "USR-DOC2", "Dr. Marcus Reynolds, MD", "doctor.marcus@hospital.org", "+1 (555) 100-0003", "DEP-NEURO", "Neurology", "Cerebrovascular & Stroke Specialist", "MED-LIC-44120", "MD, Johns Hopkins University", 18, 175.0, "available", "Mon,Wed,Fri", "09:00 - 17:00", "Suite 405", now);
        insertDoc("DOC-SARAH", "USR-DOC3", "Dr. Sarah Jenkins, MD", "doctor.sarah@hospital.org", "+1 (555) 100-0004", "DEP-PEDIA", "Pediatrics", "Pediatric Intensive Care & Neonatology", "MED-LIC-61902", "MD, FAAP, Stanford University", 11, 120.0, "in_consultation", "Mon,Tue,Thu,Fri", "08:30 - 16:30", "Suite 204", now);
        insertDoc("DOC-KIM", null, "Dr. David Kim, MD", "david.kim@hospital.org", "+1 (555) 100-0010", "DEP-ORTHO", "Orthopedics", "Joint Replacement & Sports Medicine", "MED-LIC-32918", "MD, Columbia University", 12, 160.0, "available", "Tue,Thu,Sat", "09:00 - 17:00", "Suite 112", now);
        insertDoc("DOC-RIVERA", null, "Dr. Robert Rivera, MD", "robert.rivera@hospital.org", "+1 (555) 100-0012", "DEP-EMERG", "Emergency & Trauma", "Emergency Medicine & Acute Trauma Care", "MED-LIC-99124", "MD, FACEP, Johns Hopkins University", 16, 140.0, "available", "Mon,Tue,Wed,Thu,Sat", "07:00 - 15:00", "Trauma Bay 1", now);
        insertDoc("DOC-HAYES", null, "Dr. Laura Hayes, MD", "laura.hayes@hospital.org", "+1 (555) 100-0015", "DEP-GENMED", "General Internal Medicine", "Internal Medicine & Preventive Care", "MED-LIC-77401", "MD, FACP, Yale School of Medicine", 15, 130.0, "available", "Mon,Tue,Wed,Thu,Fri", "08:30 - 16:30", "Suite 101", now);
        insertDoc("DOC-SHARMA", null, "Dr. Priya Sharma, MD", "priya.sharma@hospital.org", "+1 (555) 100-0018", "DEP-CARDIO", "Cardiology", "Cardiac Electrophysiology & Arrhythmia", "MED-LIC-55291", "MD, FHRS, Oxford University", 13, 165.0, "available", "Tue,Wed,Fri,Sat", "09:00 - 17:00", "Suite 305", now);

        insertBed("BED-ICU-101", "ICU-1", "Bed-A", "DEP-CARDIO", "Cardiology", "ICU", "occupied", 450.0, "PAT-1001", "Eleanor Vance", "2026-11-05 14:00:00");
        insertBed("BED-ICU-102", "ICU-1", "Bed-B", "DEP-CARDIO", "Cardiology", "ICU", "available", 450.0, null, null, null);
        insertBed("BED-GEN-201", "Ward-2A", "Bed-1", "DEP-GENMED", "General Internal Medicine", "General", "occupied", 150.0, "PAT-1002", "Robert Sterling", "2026-11-06 09:30:00");
        insertBed("BED-GEN-202", "Ward-2A", "Bed-2", "DEP-GENMED", "General Internal Medicine", "General", "available", 150.0, null, null, null);
        insertBed("BED-PVT-301", "Suite-301", "Bed-1", "DEP-NEURO", "Neurology", "Private", "available", 300.0, null, null, null);
        insertBed("BED-PED-401", "Pedia-4", "Bed-1", "DEP-PEDIA", "Pediatrics", "Pediatrics", "maintenance", 180.0, null, null, null);

        insertPatient("PAT-1001", "USR-PAT1", "Eleanor", "Vance", "Eleanor Vance", "1982-04-14", "Female", "O+", "+1 (555) 200-0001", "patient.doe@hospital.org", "124 Maple Street, Metro City", "Thomas Vance (Spouse)", "+1 (555) 200-0099", "Blue Cross Shield", "BC-8891234-A", "admitted", "BED-ICU-101", "Penicillin, Shellfish", "Hypertension, Mild Asthma", now);
        insertPatient("PAT-1002", null, "Robert", "Sterling", "Robert Sterling", "1965-09-22", "Male", "A+", "+1 (555) 200-0002", "robert.sterling@example.com", "58 Pine Avenue, Metro City", "Marian Sterling (Wife)", "+1 (555) 200-0088", "Aetna Health Care", "AET-771203", "admitted", "BED-GEN-201", "Sulfa drugs", "Type 2 Diabetes", now);
        insertPatient("PAT-1003", null, "Sophia", "Martinez", "Sophia Martinez", "1995-11-03", "Female", "B+", "+1 (555) 200-0003", "sophia.m@example.com", "91 Oak Boulevard, Metro City", "Carlos Martinez (Father)", "+1 (555) 200-0077", "UnitedHealthcare", "UHC-456102", "outpatient", null, "None known", "None", now);
        insertPatient("PAT-1004", null, "Liam", "O’Connor", "Liam O’Connor", "2016-07-19", "Male", "AB+", "+1 (555) 200-0004", "oconnor.family@example.com", "33 Elm Terrace, Metro City", "Brigid O’Connor (Mother)", "+1 (555) 200-0066", "Cigna Global", "CGN-99821", "outpatient", null, "Peanuts", "Pediatric Allergic Rhinitis", now);

        jdbc.update("INSERT INTO patient_admissions (id, patient_id, bed_id, admission_date, reason, doctor_id, status, notes, created_at) VALUES (?, ?, ?, ?, ?, ?, 'admitted', ?, ?)",
                "ADM-101", "PAT-1001", "BED-ICU-101", "2026-11-05 14:00:00", "Acute Coronary Syndrome observation", "DOC-CHEN", "Continuous telemetry monitoring required.", now);
        jdbc.update("INSERT INTO patient_admissions (id, patient_id, bed_id, admission_date, reason, doctor_id, status, notes, created_at) VALUES (?, ?, ?, ?, ?, ?, 'admitted', ?, ?)",
                "ADM-102", "PAT-1002", "BED-GEN-201", "2026-11-06 09:30:00", "Diabetic ketoacidosis stabilization", "DOC-MARCUS", "IV insulin protocol active.", now);

        jdbc.update("INSERT INTO medical_records (id, patient_id, doctor_id, doctor_name, record_type, diagnosis, prescription, symptoms, vitals, notes, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "REC-101", "PAT-1001", "DOC-CHEN", "Dr. Emily Chen, MD", "consultation", "Ischemic Heart Disease with Mild Angina", "Atorvastatin 40mg once daily; Metoprolol 25mg twice daily", "Chest tightness on exertion, shortness of breath", "{\"bp\":\"138/88 mmHg\",\"hr\":\"76 bpm\",\"temp\":\"98.6 F\",\"spo2\":\"98%\"}", "Echocardiogram scheduled. Advised low-sodium cardiac diet.", now);
        jdbc.update("INSERT INTO medical_records (id, patient_id, doctor_id, doctor_name, record_type, diagnosis, prescription, symptoms, vitals, notes, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "REC-102", "PAT-1002", "DOC-MARCUS", "Dr. Marcus Reynolds, MD", "diagnosis", "Type 2 Diabetes Mellitus with Peripheral Neuropathy", "Metformin 1000mg twice daily; Gabapentin 300mg at bedtime", "Numbness and tingling in feet bilaterally", "{\"bp\":\"124/80 mmHg\",\"hr\":\"72 bpm\",\"temp\":\"98.4 F\",\"spo2\":\"99%\"}", "Blood sugar logs to be reviewed weekly.", now);

        insertApt("APT-1001", "PAT-1001", "Eleanor Vance", "DOC-CHEN", "Dr. Emily Chen, MD", "DEP-CARDIO", "Cardiology", today, "10:00 AM - 10:30 AM", "Cardiac follow-up & ECG evaluation", "follow_up", "confirmed", "Patient currently in ICU Bed A", now);
        insertApt("APT-1002", "PAT-1003", "Sophia Martinez", "DOC-MARCUS", "Dr. Marcus Reynolds, MD", "DEP-NEURO", "Neurology", today, "11:30 AM - 12:00 PM", "Persistent migraine headaches and visual aura", "specialist_consultation", "scheduled", "First-time consultation", now);
        insertApt("APT-1003", "PAT-1004", "Liam O’Connor", "DOC-SARAH", "Dr. Sarah Jenkins, MD", "DEP-PEDIA", "Pediatrics", today, "02:00 PM - 02:30 PM", "Routine pediatric health check & vaccination", "general_checkup", "in_progress", "Parent present in clinic", now);

        insertStaff("STF-101", "USR-STAFF1", "Nurse Clara Barton", "staff.nurse@hospital.org", "+1 (555) 100-0005", "nurse", "DEP-CARDIO", "Cardiology", "morning", "2023-01-15", 72000.0, now);
        insertStaff("STF-102", "USR-STAFF2", "James Wilson", "reception@hospital.org", "+1 (555) 100-0006", "receptionist", "DEP-EMERG", "Emergency & Trauma", "morning", "2024-03-01", 48000.0, now);
        insertStaff("STF-103", "USR-ACCT", "Patricia Mills", "accountant@hospital.org", "+1 (555) 100-0007", "accountant", null, "Administration", "morning", "2022-08-10", 65000.0, now);
        insertStaff("STF-104", null, "Michael Chang", "michael.chang@hospital.org", "+1 (555) 100-0020", "pharmacist", null, "Pharmacy Services", "rotating", "2023-06-01", 88000.0, now);
        insertStaff("STF-105", null, "Elena Rostova", "elena.rostova@hospital.org", "+1 (555) 100-0021", "lab_technician", null, "Pathology & Lab", "evening", "2023-11-15", 58000.0, now);

        insertInvoice("INV-1001", "PAT-1001", "Eleanor Vance", "APT-1001", today, today, 600.0, 30.0, 0.0, 630.0, 630.0, "paid", "Covered partly by Blue Cross Shield", now);
        insertInvoice("INV-1002", "PAT-1002", "Robert Sterling", null, today, today, 350.0, 17.5, 50.0, 317.5, 150.0, "partially_paid", "Outstanding balance due upon discharge", now);
        insertInvoice("INV-1003", "PAT-1003", "Sophia Martinez", "APT-1002", today, today, 175.0, 8.75, 0.0, 183.75, 0.0, "unpaid", "Neurology specialist consultation fee", now);

        jdbc.update("INSERT INTO invoice_items (id, invoice_id, description, item_type, quantity, unit_price, total_price) VALUES (?, ?, ?, ?, ?, ?, ?)", "ITM-1", "INV-1001", "Cardiology Comprehensive Consultation", "consultation", 1, 150.0, 150.0);
        jdbc.update("INSERT INTO invoice_items (id, invoice_id, description, item_type, quantity, unit_price, total_price) VALUES (?, ?, ?, ?, ?, ?, ?)", "ITM-2", "INV-1001", "ICU Specialized Ward Bed (1 Day)", "room_charge", 1, 450.0, 450.0);
        jdbc.update("INSERT INTO invoice_items (id, invoice_id, description, item_type, quantity, unit_price, total_price) VALUES (?, ?, ?, ?, ?, ?, ?)", "ITM-3", "INV-1002", "General Ward Bed (2 Days)", "room_charge", 2, 150.0, 300.0);
        jdbc.update("INSERT INTO invoice_items (id, invoice_id, description, item_type, quantity, unit_price, total_price) VALUES (?, ?, ?, ?, ?, ?, ?)", "ITM-4", "INV-1002", "Blood Glucose Profile & HbA1c Lab Panel", "laboratory", 1, 50.0, 50.0);
        jdbc.update("INSERT INTO invoice_items (id, invoice_id, description, item_type, quantity, unit_price, total_price) VALUES (?, ?, ?, ?, ?, ?, ?)", "ITM-5", "INV-1003", "Neurology Specialist Consultation", "consultation", 1, 175.0, 175.0);

        jdbc.update("INSERT INTO payments (id, invoice_id, amount, payment_method, reference_number, notes, payment_date, processed_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "PAY-1001", "INV-1001", 630.0, "insurance", "INS-CLAIM-7729", "Processed via Blue Cross portal", today, "Patricia Mills", now);
        jdbc.update("INSERT INTO payments (id, invoice_id, amount, payment_method, reference_number, notes, payment_date, processed_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "PAY-1002", "INV-1002", 150.0, "credit_card", "TXN-CARD-4491", "Initial co-pay on admission", today, "James Wilson", now);

        insertSetting("hospital_name", "Metropolitan General Hospital", "Official Hospital Organization Name");
        insertSetting("hospital_code", "MGH-HEALTH", "Internal Identification Code");
        insertSetting("hospital_phone", "+1 (555) 234-5678", "Main Inquiries Phone");
        insertSetting("emergency_hotline", "911 / +1 (555) 911-0000", "Emergency Triage & Ambulance Hotline");
        insertSetting("hospital_email", "info@metrogeneral.org", "Official Contact Email");
        insertSetting("hospital_address", "742 Healthcare Boulevard, Metro City, MC 90210", "Physical Campus Location");
        insertSetting("currency_symbol", "$", "Billing Currency Symbol");
        insertSetting("tax_rate_percent", "5.0", "Standard Service Tax Percentage");
        insertSetting("visitor_hours", "09:00 AM - 08:00 PM", "General Ward Visiting Hours");

        jdbc.update("INSERT INTO audit_logs (id, user_id, user_name, user_role, action, module, details, ip_address, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "LOG-1", "USR-ADMIN", "Dr. Arthur Vance", "admin", "SYSTEM_INITIALIZATION", "admin", "Hospital database schema initialized and initial catalog seeded.", "127.0.0.1", now);

        insertLabTest("LAB-CBC", "Complete Blood Count (CBC)", "CBC", "Hematology", 45.0, "WBC: 4.5-11.0 K/uL, RBC: 4.3-5.9 M/uL, Hb: 13.5-17.5 g/dL", "Blood", now);
        insertLabTest("LAB-LIPID", "Comprehensive Lipid Panel", "LIPID", "Biochemistry", 65.0, "Total Chol < 200 mg/dL, HDL > 40 mg/dL, LDL < 100 mg/dL", "Serum", now);
        insertLabTest("LAB-HBA1C", "Hemoglobin A1c Glycated Panel", "HBA1C", "Endocrine", 50.0, "Non-diabetic: < 5.7%, Pre-diabetic: 5.7-6.4%", "Blood", now);
        insertLabTest("LAB-CMP", "Comprehensive Metabolic Panel (CMP)", "CMP", "Biochemistry", 75.0, "Glucose: 70-99 mg/dL, BUN: 7-20 mg/dL, Cr: 0.6-1.2 mg/dL", "Serum", now);
        insertLabTest("LAB-ECG", "12-Lead Diagnostic Electrocardiogram", "ECG-12", "Cardiology", 120.0, "Normal Sinus Rhythm (60-100 bpm)", "Imaging", now);

        jdbc.update("INSERT INTO lab_orders (id, patient_id, patient_name, doctor_id, doctor_name, test_id, test_name, status, result_value, normal_range, notes, ordered_at, completed_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "LBO-101", "PAT-1001", "Eleanor Vance", "DOC-CHEN", "Dr. Emily Chen, MD", "LAB-LIPID", "Comprehensive Lipid Panel", "completed", "Total Chol: 215 mg/dL (Borderline High), HDL: 42 mg/dL, LDL: 135 mg/dL", "Total Chol < 200, LDL < 100", "Elevated LDL noted. Dietary modification recommended.", now, today);
        jdbc.update("INSERT INTO lab_orders (id, patient_id, patient_name, doctor_id, doctor_name, test_id, test_name, status, result_value, normal_range, notes, ordered_at, completed_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "LBO-102", "PAT-1002", "Robert Sterling", "DOC-MARCUS", "Dr. Marcus Reynolds, MD", "LAB-HBA1C", "Hemoglobin A1c Glycated Panel", "completed", "HbA1c: 7.8% (Elevated)", "< 5.7%", "Consistent with Type 2 Diabetes; continue oral hypoglycemics.", now, today);
        jdbc.update("INSERT INTO lab_orders (id, patient_id, patient_name, doctor_id, doctor_name, test_id, test_name, status, result_value, normal_range, notes, ordered_at, completed_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "LBO-103", "PAT-1003", "Sophia Martinez", "DOC-MARCUS", "Dr. Marcus Reynolds, MD", "LAB-CMP", "Comprehensive Metabolic Panel (CMP)", "ordered", null, "Glucose: 70-99 mg/dL", "Routine baseline workup before initiating therapy", now, null);

        insertMedicine("MED-ATOR", "Lipitor 20mg", "Atorvastatin Calcium", "Cardiovascular", "Tablet", 1.25, 450, 50, "2028-05-30", "in_stock", now);
        insertMedicine("MED-METF", "Glucophage 500mg", "Metformin Hydrochloride", "Endocrine", "Tablet", 0.85, 620, 60, "2027-12-15", "in_stock", now);
        insertMedicine("MED-AMOX", "Amoxil 500mg", "Amoxicillin Trihydrate", "Antibiotics", "Capsule", 1.50, 320, 40, "2027-08-20", "in_stock", now);
        insertMedicine("MED-LISN", "Prinivil 10mg", "Lisinopril", "Cardiovascular", "Tablet", 0.95, 280, 50, "2028-03-10", "in_stock", now);
        insertMedicine("MED-OMEP", "Prilosec 20mg", "Omeprazole Delayed-Release", "Gastrointestinal", "Capsule", 1.10, 18, 30, "2027-10-31", "low_stock", now);
        insertMedicine("MED-PARA", "Tylenol Extra Strength 500mg", "Acetaminophen / Paracetamol", "Analgesics", "Tablet", 0.40, 850, 100, "2028-11-30", "in_stock", now);

        jdbc.update("INSERT INTO prescriptions (id, patient_id, patient_name, doctor_id, doctor_name, appointment_id, diagnosis, status, dispensed_by, dispensed_at, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "RX-1001", "PAT-1001", "Eleanor Vance", "DOC-CHEN", "Dr. Emily Chen, MD", "APT-1001", "Ischemic Heart Disease and Dyslipidemia", "dispensed", "Michael Chang (Pharmacist)", today, now);
        jdbc.update("INSERT INTO prescriptions (id, patient_id, patient_name, doctor_id, doctor_name, appointment_id, diagnosis, status, dispensed_by, dispensed_at, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "RX-1002", "PAT-1002", "Robert Sterling", "DOC-MARCUS", "Dr. Marcus Reynolds, MD", null, "Type 2 Diabetes Glycemic Control", "pending", null, null, now);

        jdbc.update("INSERT INTO prescription_items (id, prescription_id, medicine_id, medicine_name, dosage, frequency, duration_days, quantity, unit_price, dispensed_quantity) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "RXI-1", "RX-1001", "MED-ATOR", "Lipitor 20mg (Atorvastatin)", "20mg", "Once daily at bedtime", 30, 30, 1.25, 30);
        jdbc.update("INSERT INTO prescription_items (id, prescription_id, medicine_id, medicine_name, dosage, frequency, duration_days, quantity, unit_price, dispensed_quantity) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "RXI-2", "RX-1001", "MED-LISN", "Prinivil 10mg (Lisinopril)", "10mg", "Once daily in the morning", 30, 30, 0.95, 30);
        jdbc.update("INSERT INTO prescription_items (id, prescription_id, medicine_id, medicine_name, dosage, frequency, duration_days, quantity, unit_price, dispensed_quantity) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "RXI-3", "RX-1002", "MED-METF", "Glucophage 500mg (Metformin)", "500mg", "Twice daily with meals", 30, 60, 0.85, 0);

        insertBiometric("BIO-1", "USR-ADMIN", "fp-cred-admin", "Apple Touch ID / MacBook Pro", now);
        insertBiometric("BIO-2", "USR-DOC1", "fp-cred-doc1", "Hospital Workstation Biometric Reader", now);
        insertBiometric("BIO-3", "USR-STAFF1", "fp-cred-staff1", "Nurse Station Touch Sensor", now);
        insertBiometric("BIO-4", "USR-ACCT", "fp-cred-acct", "Financial Terminal Biometric", now);
        insertBiometric("BIO-5", "USR-PAT1", "fp-cred-pat1", "Patient Mobile Device Biometric", now);
    }

    private void insertUser(String id, String email, String hash, String name, String role, String phone, String now) {
        jdbc.update("INSERT INTO users (id, email, password_hash, name, role, phone, is_active, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?)",
                id, email, hash, name, role, phone, now, now);
    }

    private void insertDept(String id, String name, String code, String desc, String headDocId, String headDocName, String floor, String ext, int cap, String now) {
        jdbc.update("INSERT INTO departments (id, name, code, description, head_doctor_id, head_doctor_name, floor, phone_extension, capacity, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'active', ?)",
                id, name, code, desc, headDocId, headDocName, floor, ext, cap, now);
    }

    private void insertDoc(String id, String userId, String name, String email, String phone, String deptId, String deptName, String spec, String lic, String qual, int exp, double fee, String status, String days, String shift, String room, String now) {
        jdbc.update("INSERT INTO doctors (id, user_id, name, email, phone, department_id, department_name, specialization, license_number, qualification, experience_years, consultation_fee, availability_status, schedule_days, shift_hours, room_number, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, userId, name, email, phone, deptId, deptName, spec, lic, qual, exp, fee, status, days, shift, room, now);
    }

    private void insertBed(String id, String room, String bed, String deptId, String deptName, String ward, String status, double rate, String patId, String patName, String admittedAt) {
        jdbc.update("INSERT INTO beds (id, room_number, bed_number, department_id, department_name, ward_type, status, daily_rate, current_patient_id, current_patient_name, admitted_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, room, bed, deptId, deptName, ward, status, rate, patId, patName, admittedAt);
    }

    private void insertPatient(String id, String userId, String fname, String lname, String name, String dob, String gender, String bg, String phone, String email, String addr, String ecName, String ecPhone, String insProv, String insPol, String status, String bedId, String allergies, String chronic, String now) {
        jdbc.update("INSERT INTO patients (id, user_id, first_name, last_name, name, date_of_birth, gender, blood_group, phone, email, address, emergency_contact_name, emergency_contact_phone, insurance_provider, insurance_policy_number, status, bed_id, allergies, chronic_conditions, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, userId, fname, lname, name, dob, gender, bg, phone, email, addr, ecName, ecPhone, insProv, insPol, status, bedId, allergies, chronic, now);
    }

    private void insertApt(String id, String patId, String patName, String docId, String docName, String deptId, String deptName, String date, String slot, String reason, String type, String status, String notes, String now) {
        jdbc.update("INSERT INTO appointments (id, patient_id, patient_name, doctor_id, doctor_name, department_id, department_name, appointment_date, time_slot, reason, type, status, notes, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, patId, patName, docId, docName, deptId, deptName, date, slot, reason, type, status, notes, now, now);
    }

    private void insertStaff(String id, String userId, String name, String email, String phone, String role, String deptId, String deptName, String shift, String joinDate, double salary, String now) {
        jdbc.update("INSERT INTO staff (id, user_id, name, email, phone, role, department_id, department_name, shift, status, joining_date, salary, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'active', ?, ?, ?)",
                id, userId, name, email, phone, role, deptId, deptName, shift, joinDate, salary, now);
    }

    private void insertInvoice(String id, String patId, String patName, String aptId, String issue, String due, double sub, double tax, double disc, double total, double paid, String status, String notes, String now) {
        jdbc.update("INSERT INTO invoices (id, patient_id, patient_name, appointment_id, issue_date, due_date, subtotal, tax_amount, discount_amount, total_amount, paid_amount, status, notes, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, patId, patName, aptId, issue, due, sub, tax, disc, total, paid, status, notes, now);
    }

    private void insertSetting(String key, String value, String desc) {
        jdbc.update("INSERT INTO hospital_settings (\"key\", \"value\", description) VALUES (?, ?, ?)", key, value, desc);
    }

    private void insertLabTest(String id, String name, String code, String cat, double price, String range, String sample, String now) {
        jdbc.update("INSERT INTO lab_tests (id, name, code, category, price, normal_range, sample_type, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                id, name, code, cat, price, range, sample, now);
    }

    private void insertMedicine(String id, String name, String gen, String cat, String form, double price, int stock, int reorder, String exp, String status, String now) {
        jdbc.update("INSERT INTO medicines (id, name, generic_name, category, dosage_form, unit_price, stock_quantity, reorder_level, expiry_date, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                id, name, gen, cat, form, price, stock, reorder, exp, status, now);
    }

    private void insertBiometric(String id, String userId, String credId, String device, String now) {
        jdbc.update("INSERT INTO biometric_credentials (id, user_id, credential_id, device_name, created_at) VALUES (?, ?, ?, ?, ?)",
                id, userId, credId, device, now);
    }

    private void seedDefaultPaymentMethods() {
        Long pmCount = jdbc.queryForObject("SELECT COUNT(*) FROM payment_methods", Long.class);
        if (pmCount != null && pmCount > 0) {
            return;
        }
        String now = HelperUtil.nowUtc();
        insertPaymentMethod("PM-1001", "USR-PAT1", "credit_card", "Visa Platinum", "Visa", "**** **** **** 4242", "09/29", 1, now);
        insertPaymentMethod("PM-1002", "USR-PAT1", "upi", "Google Pay UPI", "Google Pay", "eleanor.vance@okicici", null, 0, now);
        insertPaymentMethod("PM-1003", "USR-PAT1", "insurance", "Blue Cross Shield PPO", "Blue Cross Shield", "BC-8891234-A", null, 0, now);
        insertPaymentMethod("PM-1004", "USR-ADMIN", "bank_transfer", "Hospital Corporate Escrow", "Chase Treasury ACH", "**** 8810", null, 1, now);
    }

    private void insertPaymentMethod(String id, String userId, String type, String label, String provider, String masked, String expiry, int isDefault, String now) {
        jdbc.update("""
                INSERT INTO payment_methods (id, user_id, method_type, label, provider, masked_account, expiry, is_default, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'active', ?)
                """, id, userId, type, label, provider, masked, expiry, isDefault, now);
    }
}
