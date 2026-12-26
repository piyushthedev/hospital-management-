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

    private static final String USR_ADMIN = "USR-ADMIN";
    private static final String USR_DOC1 = "USR-DOC1";
    private static final String USR_STAFF1 = "USR-STAFF1";
    private static final String USR_ACCT = "USR-ACCT";
    private static final String USR_PAT1 = "USR-PAT1";

    private static final String ROLE_ADMIN = "admin";
    private static final String ROLE_DOCTOR = "doctor";

    private static final String DEP_CARDIO = "DEP-CARDIO";
    private static final String DEP_NEURO = "DEP-NEURO";
    private static final String DEP_PEDIA = "DEP-PEDIA";
    private static final String DEP_EMERG = "DEP-EMERG";
    private static final String DEP_GENMED = "DEP-GENMED";

    private static final String DEPT_CARDIO = "Cardiology";
    private static final String DEPT_NEURO = "Neurology";
    private static final String DEPT_PEDIA = "Pediatrics";
    private static final String DEPT_EMERG = "Emergency & Trauma";
    private static final String DEPT_GENMED = "General Internal Medicine";

    private static final String DOC_CHEN = "DOC-CHEN";
    private static final String DOC_MARCUS = "DOC-MARCUS";
    private static final String DOC_SARAH = "DOC-SARAH";
    private static final String NAME_DR_CHEN = "Dr. Emily Chen, MD";
    private static final String NAME_DR_MARCUS = "Dr. Marcus Reynolds, MD";
    private static final String NAME_DR_SARAH = "Dr. Sarah Jenkins, MD";

    private static final String NAME_ELEANOR = "Eleanor Vance";
    private static final String NAME_ROBERT = "Robert Sterling";
    private static final String NAME_SOPHIA = "Sophia Martinez";

    private static final String PAT_1001 = "PAT-1001";
    private static final String PAT_1002 = "PAT-1002";
    private static final String PAT_1003 = "PAT-1003";

    private static final String BED_ICU_101 = "BED-ICU-101";
    private static final String BED_GEN_201 = "BED-GEN-201";
    private static final String BED_1 = "Bed-1";

    private static final String APT_1001 = "APT-1001";
    private static final String INV_1001 = "INV-1001";
    private static final String INV_1002 = "INV-1002";
    private static final String RX_1001 = "RX-1001";

    private static final String STATUS_AVAILABLE = "available";
    private static final String STATUS_IN_STOCK = "in_stock";
    private static final String SHIFT_DEFAULT = "09:00 - 17:00";
    private static final String SHIFT_MORNING = "morning";
    private static final String TYPE_CONSULTATION = "consultation";
    private static final String FORM_TABLET = "Tablet";

    private static final String SQL_INSERT_USER =
            "INSERT INTO users (id, email, password_hash, name, role, phone, is_active, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?)";
    private static final String SQL_INSERT_DEPT =
            "INSERT INTO departments (id, name, code, description, head_doctor_id, head_doctor_name, floor, phone_extension, capacity, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'active', ?)";
    private static final String SQL_INSERT_DOC =
            "INSERT INTO doctors (id, user_id, name, email, phone, department_id, department_name, specialization, license_number, qualification, experience_years, consultation_fee, availability_status, schedule_days, shift_hours, room_number, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERT_BED =
            "INSERT INTO beds (id, room_number, bed_number, department_id, department_name, ward_type, status, daily_rate, current_patient_id, current_patient_name, admitted_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERT_PATIENT =
            "INSERT INTO patients (id, user_id, first_name, last_name, name, date_of_birth, gender, blood_group, phone, email, address, emergency_contact_name, emergency_contact_phone, insurance_provider, insurance_policy_number, status, bed_id, allergies, chronic_conditions, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERT_ADMISSION =
            "INSERT INTO patient_admissions (id, patient_id, bed_id, admission_date, reason, doctor_id, status, notes, created_at) VALUES (?, ?, ?, ?, ?, ?, 'admitted', ?, ?)";
    private static final String SQL_INSERT_RECORD =
            "INSERT INTO medical_records (id, patient_id, doctor_id, doctor_name, record_type, diagnosis, prescription, symptoms, vitals, notes, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERT_APT =
            "INSERT INTO appointments (id, patient_id, patient_name, doctor_id, doctor_name, department_id, department_name, appointment_date, time_slot, reason, type, status, notes, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERT_STAFF =
            "INSERT INTO staff (id, user_id, name, email, phone, role, department_id, department_name, shift, status, joining_date, salary, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'active', ?, ?, ?)";
    private static final String SQL_INSERT_INVOICE =
            "INSERT INTO invoices (id, patient_id, patient_name, appointment_id, issue_date, due_date, subtotal, tax_amount, discount_amount, total_amount, paid_amount, status, notes, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERT_INVOICE_ITEM =
            "INSERT INTO invoice_items (id, invoice_id, description, item_type, quantity, unit_price, total_price) VALUES (?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERT_PAYMENT =
            "INSERT INTO payments (id, invoice_id, amount, payment_method, reference_number, notes, payment_date, processed_by, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERT_SETTING =
            "INSERT INTO hospital_settings (\"key\", \"value\", description) VALUES (?, ?, ?)";
    private static final String SQL_INSERT_LAB_TEST =
            "INSERT INTO lab_tests (id, name, code, category, price, normal_range, sample_type, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERT_LAB_ORDER =
            "INSERT INTO lab_orders (id, patient_id, patient_name, doctor_id, doctor_name, test_id, test_name, status, result_value, normal_range, notes, scheduled_date, time_slot, collection_type, ordered_at, completed_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERT_MEDICINE =
            "INSERT INTO medicines (id, name, generic_name, category, dosage_form, unit_price, stock_quantity, reorder_level, expiry_date, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERT_PRESCRIPTION =
            "INSERT INTO prescriptions (id, patient_id, patient_name, doctor_id, doctor_name, appointment_id, diagnosis, status, dispensed_by, dispensed_at, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERT_PRESCRIPTION_ITEM =
            "INSERT INTO prescription_items (id, prescription_id, medicine_id, medicine_name, dosage, frequency, duration_days, quantity, unit_price, dispensed_quantity) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String SQL_INSERT_BIOMETRIC =
            "INSERT INTO biometric_credentials (id, user_id, credential_id, device_name, created_at) VALUES (?, ?, ?, ?, ?)";
    private static final String SQL_INSERT_PAYMENT_METHOD =
            "INSERT INTO payment_methods (id, user_id, method_type, label, provider, masked_account, expiry, is_default, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'active', ?)";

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
        if (cols.isEmpty()) {
            return;
        }
        String dt = String.valueOf(cols.get(0).get("data_type")).toLowerCase();
        if (!dt.contains("int")) {
            return;
        }

        List<Map<String, Object>> legacyPatients = jdbc.queryForList("SELECT * FROM patients");
        List<Map<String, Object>> legacyDoctors = jdbc.queryForList("SELECT * FROM doctors");

        jdbc.execute("DROP TABLE IF EXISTS appointments CASCADE");
        jdbc.execute("DROP TABLE IF EXISTS patients CASCADE");
        jdbc.execute("DROP TABLE IF EXISTS doctors CASCADE");
        createSchema();
        migrateLegacyPatients(legacyPatients);
        migrateLegacyDoctors(legacyDoctors);
    }

    private void migrateLegacyPatients(List<Map<String, Object>> legacyPatients) {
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
    }

    private void migrateLegacyDoctors(List<Map<String, Object>> legacyDoctors) {
        for (Map<String, Object> d : legacyDoctors) {
            String did = "DOC-LEG-" + d.get("id");
            jdbc.update("""
                    INSERT INTO doctors (id, name, email, phone, department_id, department_name, specialization, license_number, consultation_fee, availability_status, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    did,
                    HelperUtil.str(d, "name", "Doctor"),
                    HelperUtil.str(d, "email", ""),
                    HelperUtil.str(d, "phone", ""),
                    DEP_CARDIO,
                    DEPT_CARDIO,
                    HelperUtil.str(d, "specialization", DEPT_CARDIO),
                    "MED-LEG-" + d.get("id"),
                    HelperUtil.toDouble(d.get("consultation_fee"), 50.0),
                    STATUS_AVAILABLE,
                    HelperUtil.nowUtc()
            );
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
                  must_change_password INTEGER DEFAULT 0,
                  password_changed_at VARCHAR(64),
                  created_at VARCHAR(64),
                  updated_at VARCHAR(64)
                )""");

        ensureUserPasswordColumns();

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
                  scheduled_date VARCHAR(32),
                  time_slot VARCHAR(64),
                  collection_type VARCHAR(64) DEFAULT 'walk_in',
                  report_file_name VARCHAR(255),
                  report_content_type VARCHAR(128),
                  report_file_size BIGINT,
                  report_uploaded_at VARCHAR(64),
                  report_uploaded_by VARCHAR(255),
                  ordered_at VARCHAR(64),
                  completed_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS lab_report_files (
                  order_id VARCHAR(128) PRIMARY KEY,
                  patient_id VARCHAR(128) NOT NULL,
                  file_name VARCHAR(255) NOT NULL,
                  content_type VARCHAR(128) NOT NULL,
                  file_size BIGINT NOT NULL,
                  file_data BYTEA NOT NULL,
                  uploaded_by VARCHAR(255),
                  uploaded_at VARCHAR(64)
                )""");

        ensureLabOrderSlotColumns();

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
                  batch_number VARCHAR(64),
                  manufacturer VARCHAR(255),
                  rack_location VARCHAR(64),
                  box_count INTEGER DEFAULT 0,
                  units_per_box INTEGER DEFAULT 1,
                  box_price DOUBLE PRECISION DEFAULT 0.0,
                  status VARCHAR(64) DEFAULT 'in_stock',
                  created_at VARCHAR(64)
                )""");

        ensureMedicineBoxColumns();

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS pharmacy_bills (
                  id VARCHAR(128) PRIMARY KEY,
                  invoice_id VARCHAR(128) NOT NULL,
                  patient_id VARCHAR(128) NOT NULL,
                  patient_name VARCHAR(255) NOT NULL,
                  customer_phone VARCHAR(64),
                  prescription_id VARCHAR(128),
                  items_json TEXT NOT NULL,
                  subtotal DOUBLE PRECISION NOT NULL DEFAULT 0.0,
                  discount_percent DOUBLE PRECISION NOT NULL DEFAULT 0.0,
                  discount_amount DOUBLE PRECISION NOT NULL DEFAULT 0.0,
                  tax_percent DOUBLE PRECISION NOT NULL DEFAULT 0.0,
                  tax_amount DOUBLE PRECISION NOT NULL DEFAULT 0.0,
                  total_amount DOUBLE PRECISION NOT NULL DEFAULT 0.0,
                  paid_amount DOUBLE PRECISION NOT NULL DEFAULT 0.0,
                  payment_method VARCHAR(64) DEFAULT 'cash',
                  payment_status VARCHAR(64) DEFAULT 'paid',
                  billed_by VARCHAR(255),
                  notes TEXT,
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

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS patient_notifications (
                  id VARCHAR(128) PRIMARY KEY,
                  patient_id VARCHAR(128) NOT NULL,
                  category VARCHAR(64) NOT NULL,
                  title VARCHAR(255) NOT NULL,
                  message TEXT NOT NULL,
                  ref_type VARCHAR(64),
                  ref_id VARCHAR(128),
                  is_read INTEGER DEFAULT 0,
                  created_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS patient_complaints (
                  id VARCHAR(128) PRIMARY KEY,
                  patient_id VARCHAR(128) NOT NULL,
                  category VARCHAR(64) NOT NULL,
                  subject VARCHAR(255) NOT NULL,
                  description TEXT NOT NULL,
                  status VARCHAR(64) DEFAULT 'open',
                  resolution_notes TEXT,
                  created_at VARCHAR(64),
                  updated_at VARCHAR(64)
                )""");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS patient_preferences (
                  patient_id VARCHAR(128) PRIMARY KEY,
                  email_notifications INTEGER DEFAULT 1,
                  sms_notifications INTEGER DEFAULT 1,
                  appointment_reminders INTEGER DEFAULT 1,
                  report_alerts INTEGER DEFAULT 1,
                  share_records_research INTEGER DEFAULT 0,
                  consent_telemedicine INTEGER DEFAULT 1,
                  updated_at VARCHAR(64)
                )""");

        ensurePerformanceIndexes();
    }

    private void ensurePerformanceIndexes() {
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_appointments_doctor_date ON appointments (doctor_id, appointment_date)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_appointments_patient ON appointments (patient_id)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_lab_orders_patient_status ON lab_orders (patient_id, status)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_lab_orders_doctor ON lab_orders (doctor_id)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_invoices_patient_status ON invoices (patient_id, status)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_payments_invoice ON payments (invoice_id)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_medical_records_patient ON medical_records (patient_id)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_admissions_patient_status ON patient_admissions (patient_id, status)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_audit_logs_created_at ON audit_logs (created_at)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_otp_codes_email_consumed ON otp_codes (email, consumed)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_users_role ON users (role)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_pharmacy_bills_patient ON pharmacy_bills (patient_id)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_pharmacy_bills_created_at ON pharmacy_bills (created_at)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_patient_notifications_pid ON patient_notifications (patient_id, is_read)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_patient_complaints_pid ON patient_complaints (patient_id)");
    }

    private void ensureMedicineBoxColumns() {
        jdbc.execute("ALTER TABLE medicines ADD COLUMN IF NOT EXISTS batch_number VARCHAR(64)");
        jdbc.execute("ALTER TABLE medicines ADD COLUMN IF NOT EXISTS manufacturer VARCHAR(255)");
        jdbc.execute("ALTER TABLE medicines ADD COLUMN IF NOT EXISTS rack_location VARCHAR(64)");
        jdbc.execute("ALTER TABLE medicines ADD COLUMN IF NOT EXISTS box_count INTEGER DEFAULT 0");
        jdbc.execute("ALTER TABLE medicines ADD COLUMN IF NOT EXISTS units_per_box INTEGER DEFAULT 1");
        jdbc.execute("ALTER TABLE medicines ADD COLUMN IF NOT EXISTS box_price DOUBLE PRECISION DEFAULT 0.0");
    }

    private void ensureUserPasswordColumns() {
        jdbc.execute("ALTER TABLE users ADD COLUMN IF NOT EXISTS must_change_password INTEGER DEFAULT 0");
        jdbc.execute("ALTER TABLE users ADD COLUMN IF NOT EXISTS password_changed_at VARCHAR(64)");
    }

    private void ensureLabOrderSlotColumns() {
        jdbc.execute("ALTER TABLE lab_orders ADD COLUMN IF NOT EXISTS scheduled_date VARCHAR(32)");
        jdbc.execute("ALTER TABLE lab_orders ADD COLUMN IF NOT EXISTS time_slot VARCHAR(64)");
        jdbc.execute("ALTER TABLE lab_orders ADD COLUMN IF NOT EXISTS collection_type VARCHAR(64) DEFAULT 'walk_in'");
        jdbc.execute("ALTER TABLE lab_orders ADD COLUMN IF NOT EXISTS report_file_name VARCHAR(255)");
        jdbc.execute("ALTER TABLE lab_orders ADD COLUMN IF NOT EXISTS report_content_type VARCHAR(128)");
        jdbc.execute("ALTER TABLE lab_orders ADD COLUMN IF NOT EXISTS report_file_size BIGINT");
        jdbc.execute("ALTER TABLE lab_orders ADD COLUMN IF NOT EXISTS report_uploaded_at VARCHAR(64)");
        jdbc.execute("ALTER TABLE lab_orders ADD COLUMN IF NOT EXISTS report_uploaded_by VARCHAR(255)");
        jdbc.execute("ALTER TABLE lab_orders ADD COLUMN IF NOT EXISTS report_payload TEXT");
        jdbc.execute("ALTER TABLE lab_orders ADD COLUMN IF NOT EXISTS sample_collected_at VARCHAR(64)");
        jdbc.execute("ALTER TABLE lab_orders ADD COLUMN IF NOT EXISTS pathologist_name VARCHAR(255)");
        jdbc.execute("ALTER TABLE lab_orders ADD COLUMN IF NOT EXISTS report_interpretation TEXT");
    }

    private void seedLabStaffAccount() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE LOWER(email) = LOWER(?)", Long.class, "lab.tech@hospital.org");
        if (count != null && count > 0) {
            return;
        }
        String now = HelperUtil.nowUtc();
        String labHash = ScryptUtil.hashPassword("LabStaff123!");
        insert(SQL_INSERT_USER, "USR-LABSTAFF", "lab.tech@hospital.org", labHash, "Maya Lin, MLT (Lab Staff)", "lab_staff", "+1 (555) 100-0008", now, now);
    }

    private void seedPharmacistAccount() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE LOWER(email) = LOWER(?)", Long.class, "pharmacist@hospital.org");
        if (count != null && count > 0) {
            return;
        }
        String now = HelperUtil.nowUtc();
        String pharmHash = ScryptUtil.hashPassword("Pharmacist123!");
        insert(SQL_INSERT_USER, "USR-PHARMACIST", "pharmacist@hospital.org", pharmHash, "Michael Chang, PharmD (Pharmacist)", "pharmacist", "+1 (555) 100-0009", now, now);
    }

    private void seedInitialData() {
        seedDefaultPaymentMethods();
        Long userCount = jdbc.queryForObject("SELECT COUNT(*) FROM users", Long.class);
        if (userCount != null && userCount > 0) {
            seedLabStaffAccount();
            seedPharmacistAccount();
            return;
        }

        String now = HelperUtil.nowUtc();
        String today = HelperUtil.todayUtc();

        String adminHash = ScryptUtil.hashPassword("Admin123!");
        String docHash = ScryptUtil.hashPassword("Doctor123!");
        String staffHash = ScryptUtil.hashPassword("Staff123!");
        String patHash = ScryptUtil.hashPassword("Patient123!");
        String acctHash = ScryptUtil.hashPassword("Finance123!");

        insert(SQL_INSERT_USER, USR_ADMIN, "admin@hospital.org", adminHash, "Dr. Arthur Vance (Hospital Director)", ROLE_ADMIN, "+1 (555) 100-0001", now, now);
        insert(SQL_INSERT_USER, USR_DOC1, "doctor.chen@hospital.org", docHash, NAME_DR_CHEN, ROLE_DOCTOR, "+1 (555) 100-0002", now, now);
        insert(SQL_INSERT_USER, "USR-DOC2", "doctor.marcus@hospital.org", docHash, NAME_DR_MARCUS, ROLE_DOCTOR, "+1 (555) 100-0003", now, now);
        insert(SQL_INSERT_USER, "USR-DOC3", "doctor.sarah@hospital.org", docHash, NAME_DR_SARAH, ROLE_DOCTOR, "+1 (555) 100-0004", now, now);
        insert(SQL_INSERT_USER, USR_STAFF1, "staff.nurse@hospital.org", staffHash, "Nurse Clara Barton", "staff", "+1 (555) 100-0005", now, now);
        insert(SQL_INSERT_USER, "USR-STAFF2", "reception@hospital.org", staffHash, "James Wilson (Reception)", "staff", "+1 (555) 100-0006", now, now);
        insert(SQL_INSERT_USER, USR_ACCT, "accountant@hospital.org", acctHash, "Patricia Mills (Billing)", "accountant", "+1 (555) 100-0007", now, now);
        insert(SQL_INSERT_USER, USR_PAT1, "patient.doe@hospital.org", patHash, NAME_ELEANOR, "patient", "+1 (555) 200-0001", now, now);
        seedLabStaffAccount();
        seedPharmacistAccount();

        insert(SQL_INSERT_DEPT, DEP_CARDIO, DEPT_CARDIO, "CARD", "Comprehensive heart and cardiovascular disease treatment and surgery", DOC_CHEN, NAME_DR_CHEN, "3rd Floor - Wing A", "Ext 301", 30, now);
        insert(SQL_INSERT_DEPT, DEP_NEURO, DEPT_NEURO, "NEUR", "Advanced brain, spine and central nervous system disorders care", DOC_MARCUS, NAME_DR_MARCUS, "4th Floor - Wing B", "Ext 401", 25, now);
        insert(SQL_INSERT_DEPT, DEP_PEDIA, DEPT_PEDIA, "PEDI", "Specialized medical care and wellness for infants, children and teens", DOC_SARAH, NAME_DR_SARAH, "2nd Floor - Wing C", "Ext 201", 35, now);
        insert(SQL_INSERT_DEPT, "DEP-ORTHO", "Orthopedics", "ORTH", "Bone, joint, ligament, and musculoskeletal reconstruction surgery", null, "Dr. David Kim", "1st Floor - Wing B", "Ext 105", 20, now);
        insert(SQL_INSERT_DEPT, DEP_EMERG, DEPT_EMERG, "EMRG", "24/7 Level 1 Emergency care, trauma triage and rapid resuscitation", null, "Dr. Robert Rivera", "Ground Floor", "Ext 911", 40, now);
        insert(SQL_INSERT_DEPT, DEP_GENMED, DEPT_GENMED, "GMED", "Adult primary care, chronic disease management, and wellness", null, "Dr. Laura Hayes", "1st Floor - Wing A", "Ext 101", 30, now);

        insert(SQL_INSERT_DOC, DOC_CHEN, USR_DOC1, NAME_DR_CHEN, "doctor.chen@hospital.org", "+1 (555) 100-0002", DEP_CARDIO, DEPT_CARDIO, "Interventional Cardiology", "MED-LIC-88219", "MD, FACC, Harvard Medical School", 14, 150.0, STATUS_AVAILABLE, "Mon,Tue,Wed,Thu,Fri", "08:00 - 16:00", "Suite 302", now);
        insert(SQL_INSERT_DOC, DOC_MARCUS, "USR-DOC2", NAME_DR_MARCUS, "doctor.marcus@hospital.org", "+1 (555) 100-0003", DEP_NEURO, DEPT_NEURO, "Cerebrovascular & Stroke Specialist", "MED-LIC-44120", "MD, Johns Hopkins University", 18, 175.0, STATUS_AVAILABLE, "Mon,Wed,Fri", SHIFT_DEFAULT, "Suite 405", now);
        insert(SQL_INSERT_DOC, DOC_SARAH, "USR-DOC3", NAME_DR_SARAH, "doctor.sarah@hospital.org", "+1 (555) 100-0004", DEP_PEDIA, DEPT_PEDIA, "Pediatric Intensive Care & Neonatology", "MED-LIC-61902", "MD, FAAP, Stanford University", 11, 120.0, "in_consultation", "Mon,Tue,Thu,Fri", "08:30 - 16:30", "Suite 204", now);
        insert(SQL_INSERT_DOC, "DOC-KIM", null, "Dr. David Kim, MD", "david.kim@hospital.org", "+1 (555) 100-0010", "DEP-ORTHO", "Orthopedics", "Joint Replacement & Sports Medicine", "MED-LIC-32918", "MD, Columbia University", 12, 160.0, STATUS_AVAILABLE, "Tue,Thu,Sat", SHIFT_DEFAULT, "Suite 112", now);
        insert(SQL_INSERT_DOC, "DOC-RIVERA", null, "Dr. Robert Rivera, MD", "robert.rivera@hospital.org", "+1 (555) 100-0012", DEP_EMERG, DEPT_EMERG, "Emergency Medicine & Acute Trauma Care", "MED-LIC-99124", "MD, FACEP, Johns Hopkins University", 16, 140.0, STATUS_AVAILABLE, "Mon,Tue,Wed,Thu,Sat", "07:00 - 15:00", "Trauma Bay 1", now);
        insert(SQL_INSERT_DOC, "DOC-HAYES", null, "Dr. Laura Hayes, MD", "laura.hayes@hospital.org", "+1 (555) 100-0015", DEP_GENMED, DEPT_GENMED, "Internal Medicine & Preventive Care", "MED-LIC-77401", "MD, FACP, Yale School of Medicine", 15, 130.0, STATUS_AVAILABLE, "Mon,Tue,Wed,Thu,Fri", "08:30 - 16:30", "Suite 101", now);
        insert(SQL_INSERT_DOC, "DOC-SHARMA", null, "Dr. Priya Sharma, MD", "priya.sharma@hospital.org", "+1 (555) 100-0018", DEP_CARDIO, DEPT_CARDIO, "Cardiac Electrophysiology & Arrhythmia", "MED-LIC-55291", "MD, FHRS, Oxford University", 13, 165.0, STATUS_AVAILABLE, "Tue,Wed,Fri,Sat", SHIFT_DEFAULT, "Suite 305", now);

        insert(SQL_INSERT_BED, BED_ICU_101, "ICU-1", "Bed-A", DEP_CARDIO, DEPT_CARDIO, "ICU", "occupied", 450.0, PAT_1001, NAME_ELEANOR, "2026-11-05 14:00:00");
        insert(SQL_INSERT_BED, "BED-ICU-102", "ICU-1", "Bed-B", DEP_CARDIO, DEPT_CARDIO, "ICU", STATUS_AVAILABLE, 450.0, null, null, null);
        insert(SQL_INSERT_BED, BED_GEN_201, "Ward-2A", BED_1, DEP_GENMED, DEPT_GENMED, "General", "occupied", 150.0, PAT_1002, NAME_ROBERT, "2026-11-06 09:30:00");
        insert(SQL_INSERT_BED, "BED-GEN-202", "Ward-2A", "Bed-2", DEP_GENMED, DEPT_GENMED, "General", STATUS_AVAILABLE, 150.0, null, null, null);
        insert(SQL_INSERT_BED, "BED-PVT-301", "Suite-301", BED_1, DEP_NEURO, DEPT_NEURO, "Private", STATUS_AVAILABLE, 300.0, null, null, null);
        insert(SQL_INSERT_BED, "BED-PED-401", "Pedia-4", BED_1, DEP_PEDIA, DEPT_PEDIA, DEPT_PEDIA, "maintenance", 180.0, null, null, null);

        insert(SQL_INSERT_PATIENT, PAT_1001, USR_PAT1, "Eleanor", "Vance", NAME_ELEANOR, "1982-04-14", "Female", "O+", "+1 (555) 200-0001", "patient.doe@hospital.org", "124 Maple Street, Metro City", "Thomas Vance (Spouse)", "+1 (555) 200-0099", "Blue Cross Shield", "BC-8891234-A", "admitted", BED_ICU_101, "Penicillin, Shellfish", "Hypertension, Mild Asthma", now);
        insert(SQL_INSERT_PATIENT, PAT_1002, null, "Robert", "Sterling", NAME_ROBERT, "1965-09-22", "Male", "A+", "+1 (555) 200-0002", "robert.sterling@example.com", "58 Pine Avenue, Metro City", "Marian Sterling (Wife)", "+1 (555) 200-0088", "Aetna Health Care", "AET-771203", "admitted", BED_GEN_201, "Sulfa drugs", "Type 2 Diabetes", now);
        insert(SQL_INSERT_PATIENT, PAT_1003, null, "Sophia", "Martinez", NAME_SOPHIA, "1995-11-03", "Female", "B+", "+1 (555) 200-0003", "sophia.m@example.com", "91 Oak Boulevard, Metro City", "Carlos Martinez (Father)", "+1 (555) 200-0077", "UnitedHealthcare", "UHC-456102", "outpatient", null, "None known", "None", now);
        insert(SQL_INSERT_PATIENT, "PAT-1004", null, "Liam", "O’Connor", "Liam O’Connor", "2016-07-19", "Male", "AB+", "+1 (555) 200-0004", "oconnor.family@example.com", "33 Elm Terrace, Metro City", "Brigid O’Connor (Mother)", "+1 (555) 200-0066", "Cigna Global", "CGN-99821", "outpatient", null, "Peanuts", "Pediatric Allergic Rhinitis", now);

        insert(SQL_INSERT_ADMISSION, "ADM-101", PAT_1001, BED_ICU_101, "2026-11-05 14:00:00", "Acute Coronary Syndrome observation", DOC_CHEN, "Continuous telemetry monitoring required.", now);
        insert(SQL_INSERT_ADMISSION, "ADM-102", PAT_1002, BED_GEN_201, "2026-11-06 09:30:00", "Diabetic ketoacidosis stabilization", DOC_MARCUS, "IV insulin protocol active.", now);

        insert(SQL_INSERT_RECORD, "REC-101", PAT_1001, DOC_CHEN, NAME_DR_CHEN, TYPE_CONSULTATION, "Ischemic Heart Disease with Mild Angina", "Atorvastatin 40mg once daily; Metoprolol 25mg twice daily", "Chest tightness on exertion, shortness of breath", "{\"bp\":\"138/88 mmHg\",\"hr\":\"76 bpm\",\"temp\":\"98.6 F\",\"spo2\":\"98%\"}", "Echocardiogram scheduled. Advised low-sodium cardiac diet.", now);
        insert(SQL_INSERT_RECORD, "REC-102", PAT_1002, DOC_MARCUS, NAME_DR_MARCUS, "diagnosis", "Type 2 Diabetes Mellitus with Peripheral Neuropathy", "Metformin 1000mg twice daily; Gabapentin 300mg at bedtime", "Numbness and tingling in feet bilaterally", "{\"bp\":\"124/80 mmHg\",\"hr\":\"72 bpm\",\"temp\":\"98.4 F\",\"spo2\":\"99%\"}", "Blood sugar logs to be reviewed weekly.", now);

        insert(SQL_INSERT_APT, APT_1001, PAT_1001, NAME_ELEANOR, DOC_CHEN, NAME_DR_CHEN, DEP_CARDIO, DEPT_CARDIO, today, "10:00 AM - 10:30 AM", "Cardiac follow-up & ECG evaluation", "follow_up", "confirmed", "Patient currently in ICU Bed A", now, now);
        insert(SQL_INSERT_APT, "APT-1002", PAT_1003, NAME_SOPHIA, DOC_MARCUS, NAME_DR_MARCUS, DEP_NEURO, DEPT_NEURO, today, "11:30 AM - 12:00 PM", "Persistent migraine headaches and visual aura", "specialist_consultation", "scheduled", "First-time consultation", now, now);
        insert(SQL_INSERT_APT, "APT-1003", "PAT-1004", "Liam O’Connor", DOC_SARAH, NAME_DR_SARAH, DEP_PEDIA, DEPT_PEDIA, today, "02:00 PM - 02:30 PM", "Routine pediatric health check & vaccination", "general_checkup", "in_progress", "Parent present in clinic", now, now);

        insert(SQL_INSERT_STAFF, "STF-101", USR_STAFF1, "Nurse Clara Barton", "staff.nurse@hospital.org", "+1 (555) 100-0005", "nurse", DEP_CARDIO, DEPT_CARDIO, SHIFT_MORNING, "2023-01-15", 72000.0, now);
        insert(SQL_INSERT_STAFF, "STF-102", "USR-STAFF2", "James Wilson", "reception@hospital.org", "+1 (555) 100-0006", "receptionist", DEP_EMERG, DEPT_EMERG, SHIFT_MORNING, "2024-03-01", 48000.0, now);
        insert(SQL_INSERT_STAFF, "STF-103", USR_ACCT, "Patricia Mills", "accountant@hospital.org", "+1 (555) 100-0007", "accountant", null, "Administration", SHIFT_MORNING, "2022-08-10", 65000.0, now);
        insert(SQL_INSERT_STAFF, "STF-104", null, "Michael Chang", "michael.chang@hospital.org", "+1 (555) 100-0020", "pharmacist", null, "Pharmacy Services", "rotating", "2023-06-01", 88000.0, now);
        insert(SQL_INSERT_STAFF, "STF-105", null, "Elena Rostova", "elena.rostova@hospital.org", "+1 (555) 100-0021", "lab_technician", null, "Pathology & Lab", "evening", "2023-11-15", 58000.0, now);

        insert(SQL_INSERT_INVOICE, INV_1001, PAT_1001, NAME_ELEANOR, APT_1001, today, today, 600.0, 30.0, 0.0, 630.0, 630.0, "paid", "Covered partly by Blue Cross Shield", now);
        insert(SQL_INSERT_INVOICE, INV_1002, PAT_1002, NAME_ROBERT, null, today, today, 350.0, 17.5, 50.0, 317.5, 150.0, "partially_paid", "Outstanding balance due upon discharge", now);
        insert(SQL_INSERT_INVOICE, "INV-1003", PAT_1003, NAME_SOPHIA, "APT-1002", today, today, 175.0, 8.75, 0.0, 183.75, 0.0, "unpaid", "Neurology specialist consultation fee", now);

        insert(SQL_INSERT_INVOICE_ITEM, "ITM-1", INV_1001, "Cardiology Comprehensive Consultation", TYPE_CONSULTATION, 1, 150.0, 150.0);
        insert(SQL_INSERT_INVOICE_ITEM, "ITM-2", INV_1001, "ICU Specialized Ward Bed (1 Day)", "room_charge", 1, 450.0, 450.0);
        insert(SQL_INSERT_INVOICE_ITEM, "ITM-3", INV_1002, "General Ward Bed (2 Days)", "room_charge", 2, 150.0, 300.0);
        insert(SQL_INSERT_INVOICE_ITEM, "ITM-4", INV_1002, "Blood Glucose Profile & HbA1c Lab Panel", "laboratory", 1, 50.0, 50.0);
        insert(SQL_INSERT_INVOICE_ITEM, "ITM-5", "INV-1003", "Neurology Specialist Consultation", TYPE_CONSULTATION, 1, 175.0, 175.0);

        insert(SQL_INSERT_PAYMENT, "PAY-1001", INV_1001, 630.0, "insurance", "INS-CLAIM-7729", "Processed via Blue Cross portal", today, "Patricia Mills", now);
        insert(SQL_INSERT_PAYMENT, "PAY-1002", INV_1002, 150.0, "credit_card", "TXN-CARD-4491", "Initial co-pay on admission", today, "James Wilson", now);

        insert(SQL_INSERT_SETTING, "hospital_name", "Metropolitan General Hospital", "Official Hospital Organization Name");
        insert(SQL_INSERT_SETTING, "hospital_code", "MGH-HEALTH", "Internal Identification Code");
        insert(SQL_INSERT_SETTING, "hospital_phone", "+1 (555) 234-5678", "Main Inquiries Phone");
        insert(SQL_INSERT_SETTING, "emergency_hotline", "911 / +1 (555) 911-0000", "Emergency Triage & Ambulance Hotline");
        insert(SQL_INSERT_SETTING, "hospital_email", "info@metrogeneral.org", "Official Contact Email");
        insert(SQL_INSERT_SETTING, "hospital_address", "742 Healthcare Boulevard, Metro City, MC 90210", "Physical Campus Location");
        insert(SQL_INSERT_SETTING, "currency_symbol", "$", "Billing Currency Symbol");
        insert(SQL_INSERT_SETTING, "tax_rate_percent", "5.0", "Standard Service Tax Percentage");
        insert(SQL_INSERT_SETTING, "visitor_hours", "09:00 AM - 08:00 PM", "General Ward Visiting Hours");

        insert("INSERT INTO audit_logs (id, user_id, user_name, user_role, action, module, details, ip_address, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "LOG-1", USR_ADMIN, "Dr. Arthur Vance", ROLE_ADMIN, "SYSTEM_INITIALIZATION", ROLE_ADMIN, "Hospital database schema initialized and initial catalog seeded.", "127.0.0.1", now);

        insert(SQL_INSERT_LAB_TEST, "LAB-CBC", "Complete Blood Count (CBC)", "CBC", "Hematology", 45.0, "WBC: 4.5-11.0 K/uL, RBC: 4.3-5.9 M/uL, Hb: 13.5-17.5 g/dL", "Blood", now);
        insert(SQL_INSERT_LAB_TEST, "LAB-LIPID", "Comprehensive Lipid Panel", "LIPID", "Biochemistry", 65.0, "Total Chol < 200 mg/dL, HDL > 40 mg/dL, LDL < 100 mg/dL", "Serum", now);
        insert(SQL_INSERT_LAB_TEST, "LAB-HBA1C", "Hemoglobin A1c Glycated Panel", "HBA1C", "Endocrine", 50.0, "Non-diabetic: < 5.7%, Pre-diabetic: 5.7-6.4%", "Blood", now);
        insert(SQL_INSERT_LAB_TEST, "LAB-CMP", "Comprehensive Metabolic Panel (CMP)", "CMP", "Biochemistry", 75.0, "Glucose: 70-99 mg/dL, BUN: 7-20 mg/dL, Cr: 0.6-1.2 mg/dL", "Serum", now);
        insert(SQL_INSERT_LAB_TEST, "LAB-ECG", "12-Lead Diagnostic Electrocardiogram", "ECG-12", DEPT_CARDIO, 120.0, "Normal Sinus Rhythm (60-100 bpm)", "Imaging", now);

        insert(SQL_INSERT_LAB_ORDER, "LBO-101", PAT_1001, NAME_ELEANOR, DOC_CHEN, NAME_DR_CHEN, "LAB-LIPID", "Comprehensive Lipid Panel", "completed", "Total Chol: 215 mg/dL (Borderline High), HDL: 42 mg/dL, LDL: 135 mg/dL", "Total Chol < 200, LDL < 100", "Elevated LDL noted. Dietary modification recommended.", today, "08:00 AM - 09:00 AM", "walk_in", now, today);
        insert(SQL_INSERT_LAB_ORDER, "LBO-102", PAT_1002, NAME_ROBERT, DOC_MARCUS, NAME_DR_MARCUS, "LAB-HBA1C", "Hemoglobin A1c Glycated Panel", "completed", "HbA1c: 7.8% (Elevated)", "< 5.7%", "Consistent with Type 2 Diabetes; continue oral hypoglycemics.", today, "09:00 AM - 10:00 AM", "home_collection", now, today);
        insert(SQL_INSERT_LAB_ORDER, "LBO-103", PAT_1003, NAME_SOPHIA, DOC_MARCUS, NAME_DR_MARCUS, "LAB-CMP", "Comprehensive Metabolic Panel (CMP)", "ordered", null, "Glucose: 70-99 mg/dL", "Routine baseline workup before initiating therapy", today, "10:00 AM - 11:00 AM", "walk_in", now, null);

        insert(SQL_INSERT_MEDICINE, "MED-ATOR", "Lipitor 20mg", "Atorvastatin Calcium", "Cardiovascular", FORM_TABLET, 1.25, 450, 50, "2028-05-30", STATUS_IN_STOCK, now);
        insert(SQL_INSERT_MEDICINE, "MED-METF", "Glucophage 500mg", "Metformin Hydrochloride", "Endocrine", FORM_TABLET, 0.85, 620, 60, "2027-12-15", STATUS_IN_STOCK, now);
        insert(SQL_INSERT_MEDICINE, "MED-AMOX", "Amoxil 500mg", "Amoxicillin Trihydrate", "Antibiotics", "Capsule", 1.50, 320, 40, "2027-08-20", STATUS_IN_STOCK, now);
        insert(SQL_INSERT_MEDICINE, "MED-LISN", "Prinivil 10mg", "Lisinopril", "Cardiovascular", FORM_TABLET, 0.95, 280, 50, "2028-03-10", STATUS_IN_STOCK, now);
        insert(SQL_INSERT_MEDICINE, "MED-OMEP", "Prilosec 20mg", "Omeprazole Delayed-Release", "Gastrointestinal", "Capsule", 1.10, 18, 30, "2027-10-31", "low_stock", now);
        insert(SQL_INSERT_MEDICINE, "MED-PARA", "Tylenol Extra Strength 500mg", "Acetaminophen / Paracetamol", "Analgesics", FORM_TABLET, 0.40, 850, 100, "2028-11-30", STATUS_IN_STOCK, now);

        insert(SQL_INSERT_PRESCRIPTION, RX_1001, PAT_1001, NAME_ELEANOR, DOC_CHEN, NAME_DR_CHEN, APT_1001, "Ischemic Heart Disease and Dyslipidemia", "dispensed", "Michael Chang (Pharmacist)", today, now);
        insert(SQL_INSERT_PRESCRIPTION, "RX-1002", PAT_1002, NAME_ROBERT, DOC_MARCUS, NAME_DR_MARCUS, null, "Type 2 Diabetes Glycemic Control", "pending", null, null, now);

        insert(SQL_INSERT_PRESCRIPTION_ITEM, "RXI-1", RX_1001, "MED-ATOR", "Lipitor 20mg (Atorvastatin)", "20mg", "Once daily at bedtime", 30, 30, 1.25, 30);
        insert(SQL_INSERT_PRESCRIPTION_ITEM, "RXI-2", RX_1001, "MED-LISN", "Prinivil 10mg (Lisinopril)", "10mg", "Once daily in the morning", 30, 30, 0.95, 30);
        insert(SQL_INSERT_PRESCRIPTION_ITEM, "RXI-3", "RX-1002", "MED-METF", "Glucophage 500mg (Metformin)", "500mg", "Twice daily with meals", 30, 60, 0.85, 0);

        insert(SQL_INSERT_BIOMETRIC, "BIO-1", USR_ADMIN, "fp-cred-admin", "Apple Touch ID / MacBook Pro", now);
        insert(SQL_INSERT_BIOMETRIC, "BIO-2", USR_DOC1, "fp-cred-doc1", "Hospital Workstation Biometric Reader", now);
        insert(SQL_INSERT_BIOMETRIC, "BIO-3", USR_STAFF1, "fp-cred-staff1", "Nurse Station Touch Sensor", now);
        insert(SQL_INSERT_BIOMETRIC, "BIO-4", USR_ACCT, "fp-cred-acct", "Financial Terminal Biometric", now);
        insert(SQL_INSERT_BIOMETRIC, "BIO-5", USR_PAT1, "fp-cred-pat1", "Patient Mobile Device Biometric", now);
    }

    private void insert(String sql, Object... args) {
        jdbc.update(sql, args);
    }

    private void seedDefaultPaymentMethods() {
        Long pmCount = jdbc.queryForObject("SELECT COUNT(*) FROM payment_methods", Long.class);
        if (pmCount != null && pmCount > 0) {
            return;
        }
        String now = HelperUtil.nowUtc();
        insert(SQL_INSERT_PAYMENT_METHOD, "PM-1001", USR_PAT1, "credit_card", "Visa Platinum", "Visa", "**** **** **** 4242", "09/29", 1, now);
        insert(SQL_INSERT_PAYMENT_METHOD, "PM-1002", USR_PAT1, "upi", "Google Pay UPI", "Google Pay", "eleanor.vance@okicici", null, 0, now);
        insert(SQL_INSERT_PAYMENT_METHOD, "PM-1003", USR_PAT1, "insurance", "Blue Cross Shield PPO", "Blue Cross Shield", "BC-8891234-A", null, 0, now);
        insert(SQL_INSERT_PAYMENT_METHOD, "PM-1004", USR_ADMIN, "bank_transfer", "Hospital Corporate Escrow", "Chase Treasury ACH", "**** 8810", null, 1, now);
    }
}
