package com.hospital.management.service;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.JwtUtil;
import com.hospital.management.security.ScryptUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AuthService {

    private static final String ROLE_PATIENT = "patient";
    private static final Set<String> ALLOWED_ROLES = Set.of("admin", "doctor", "staff", "lab_staff", "pharmacist", ROLE_PATIENT, "accountant");
    private static final String SQL_USER_BY_EMAIL = "SELECT * FROM users WHERE LOWER(email) = LOWER(?)";
    private static final String SQL_USER_BY_ID = "SELECT * FROM users WHERE id = ?";
    private static final String LOCAL_IP = "127.0.0.1";
    private static final String KEY_EMAIL = "email";
    private static final String KEY_PHONE = "phone";
    private static final String KEY_MESSAGE = "message";
    private static final String KEY_PURPOSE = "purpose";
    private static final String KEY_SUCCESS = "success";
    private static final String KEY_TOKEN = "token";
    private static final String KEY_IS_ACTIVE = "is_active";
    private static final String KEY_PASSWORD_HASH = "password_hash";
    private static final String PURPOSE_LOGIN = "login";
    private static final String OTP_LOCAL_DOMAIN = "@otp.hospital.local";
    private static final String USER_PREFIX = "User ";
    private static final String ERR_USER_NOT_FOUND = "User not found";
    private static final String ERR_ACCOUNT_INACTIVE = "Account is inactive. Please contact your hospital administrator.";

    private record OtpRequest(String emailInput, String phoneInput, String purpose, String code, String patientId, String patientName) {}

    private final JdbcTemplate jdbc;
    private final JwtUtil jwtUtil;
    private final AuditService audit;
    private final BillingService billingService;
    private final OtpNotificationService otpNotificationService;

    @Value("${app.otp.expose-code:true}")
    private boolean exposeOtpCode;

    @Value("${app.otp.require-live-delivery:false}")
    private boolean requireLiveOtpDelivery;

    @Value("${app.auth.allow-legacy-biometric:false}")
    private boolean allowLegacyBiometric;

    public AuthService(JdbcTemplate jdbc, JwtUtil jwtUtil, AuditService audit, BillingService billingService,
                       OtpNotificationService otpNotificationService) {
        this.jdbc = jdbc;
        this.jwtUtil = jwtUtil;
        this.audit = audit;
        this.billingService = billingService;
        this.otpNotificationService = otpNotificationService;
    }

    public Map<String, Object> login(String email, String password) {
        return login(email, password, LOCAL_IP);
    }

    public Map<String, Object> login(String email, String password, String clientIp) {
        if (HelperUtil.isBlank(email) || HelperUtil.isBlank(password)) {
            throw new ApiException("Email and password are required");
        }
        List<Map<String, Object>> users = jdbc.queryForList(SQL_USER_BY_EMAIL, email.trim());
        if (users.isEmpty()) {
            throw new ApiException(401, "Invalid email or password");
        }
        Map<String, Object> user = users.get(0);
        if (HelperUtil.toInt(user.get(KEY_IS_ACTIVE), 0) == 0) {
            throw new ApiException(401, "Account has been deactivated. Please contact hospital administrator.");
        }
        if (!ScryptUtil.verifyPassword(password, String.valueOf(user.get(KEY_PASSWORD_HASH)))) {
            throw new ApiException(401, "Invalid email or password");
        }

        String token = buildToken(user);
        boolean mustChange = HelperUtil.toInt(user.get("must_change_password"), 0) != 0;
        audit.log(String.valueOf(user.get("id")), String.valueOf(user.get("name")), String.valueOf(user.get("role")),
                "USER_LOGIN", "auth", USER_PREFIX + user.get(KEY_EMAIL) + " successfully logged in as " + user.get("role"), safeIp(clientIp));

        return Map.of(KEY_TOKEN, token, "user", stripPassword(user), "must_change_password", mustChange);
    }

    private static String safeIp(String clientIp) {
        return HelperUtil.isBlank(clientIp) ? LOCAL_IP : clientIp.trim();
    }

    public Map<String, Object> register(Map<String, Object> userData) {
        String email = HelperUtil.str(userData, KEY_EMAIL, "").trim();
        String password = HelperUtil.str(userData, "password", "");
        String name = HelperUtil.str(userData, "name", "").trim();
        String role = HelperUtil.str(userData, "role", ROLE_PATIENT).trim();
        String phone = HelperUtil.str(userData, KEY_PHONE, "");

        if (HelperUtil.isBlank(email) || HelperUtil.isBlank(password) || HelperUtil.isBlank(name)) {
            throw new ApiException("Email, password, and name are required");
        }
        if (!ALLOWED_ROLES.contains(role)) {
            throw new ApiException("Invalid role: " + role);
        }
        if (!ROLE_PATIENT.equals(role)) {
            throw new ApiException(403, "Only hospital administrators can create department accounts. Public sign-up is for patients only.");
        }

        List<Map<String, Object>> existing = jdbc.queryForList("SELECT id FROM users WHERE LOWER(email) = LOWER(?)", email);
        if (!existing.isEmpty()) {
            throw new ApiException("An account with this email already exists");
        }

        String userId = HelperUtil.generateId("USR");
        String passwordHash = ScryptUtil.hashPassword(password);
        String now = HelperUtil.nowUtc();

        jdbc.update("""
                INSERT INTO users (id, email, password_hash, name, role, phone, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?)
                """, userId, email, passwordHash, name, role, phone, now, now);

        if (ROLE_PATIENT.equals(role)) {
            linkOrCreatePatient(userId, email, name, phone, now);
        }

        Map<String, Object> safeUser = new LinkedHashMap<>();
        safeUser.put("id", userId);
        safeUser.put(KEY_EMAIL, email);
        safeUser.put("name", name);
        safeUser.put("role", role);
        safeUser.put(KEY_PHONE, phone);
        safeUser.put(KEY_IS_ACTIVE, 1);

        String token = buildToken(safeUser);
        audit.log(userId, name, role, "USER_REGISTERED", "auth", "New " + role + " account created for " + email, LOCAL_IP);

        return Map.of(KEY_TOKEN, token, "user", safeUser);
    }

    public Map<String, Object> getUserById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList(
                "SELECT id, email, name, role, phone, avatar, is_active, must_change_password, password_changed_at, created_at FROM users WHERE id = ?", id);
        return list.isEmpty() ? Map.of() : list.get(0);
    }

    public Map<String, Object> changePassword(String userId, String oldPassword, String newPassword) {
        if (HelperUtil.isBlank(newPassword) || newPassword.length() < 6) {
            throw new ApiException("New password must be at least 6 characters long");
        }
        List<Map<String, Object>> users = jdbc.queryForList(SQL_USER_BY_ID, userId);
        if (users.isEmpty()) throw new ApiException(404, ERR_USER_NOT_FOUND);
        Map<String, Object> user = users.get(0);

        if (!ScryptUtil.verifyPassword(oldPassword, String.valueOf(user.get(KEY_PASSWORD_HASH)))) {
            throw new ApiException("Current password is incorrect");
        }

        String now = HelperUtil.nowUtc();
        boolean wasFirstLogin = HelperUtil.toInt(user.get("must_change_password"), 0) != 0;
        String newHash = ScryptUtil.hashPassword(newPassword);
        jdbc.update("UPDATE users SET password_hash = ?, must_change_password = 0, password_changed_at = ?, updated_at = ? WHERE id = ?",
                newHash, now, now, userId);

        String action = wasFirstLogin ? "FIRST_LOGIN_PASSWORD_CREATED" : "PASSWORD_CHANGED";
        String detail = wasFirstLogin
                ? "Department user " + user.get(KEY_EMAIL) + " created their new password on first login"
                : "Password updated for " + user.get(KEY_EMAIL);
        audit.log(userId, String.valueOf(user.get("name")), String.valueOf(user.get("role")), action, "auth", detail, LOCAL_IP);

        return Map.of(KEY_SUCCESS, true, KEY_MESSAGE, "Password updated successfully", "user", getUserById(userId));
    }

    public Map<String, Object> updateProfile(String userId, Map<String, Object> data) {
        List<Map<String, Object>> users = jdbc.queryForList(SQL_USER_BY_ID, userId);
        if (users.isEmpty()) throw new ApiException(404, ERR_USER_NOT_FOUND);
        Map<String, Object> user = users.get(0);

        String updatedName = HelperUtil.isBlank(HelperUtil.strOrNull(data, "name")) ? String.valueOf(user.get("name")) : HelperUtil.str(data, "name", "");
        String updatedPhone = data.containsKey(KEY_PHONE) && data.get(KEY_PHONE) != null ? String.valueOf(data.get(KEY_PHONE)) : HelperUtil.str(user, KEY_PHONE, "");

        jdbc.update("UPDATE users SET name = ?, phone = ?, updated_at = ? WHERE id = ?", updatedName, updatedPhone, HelperUtil.nowUtc(), userId);
        if (ROLE_PATIENT.equals(user.get("role"))) {
            String[] parts = updatedName.trim().split("\\s+", 2);
            String first = parts.length > 0 ? parts[0] : updatedName;
            String last = parts.length > 1 ? parts[1] : "";
            jdbc.update("UPDATE patients SET first_name = ?, last_name = ?, name = ?, phone = ? WHERE user_id = ?",
                    first, last, updatedName, updatedPhone, userId);
        }
        return getUserById(userId);
    }

    public Map<String, Object> sendOtp(String email, String purpose) {
        Map<String, Object> req = new LinkedHashMap<>();
        req.put(KEY_EMAIL, email == null ? "" : email);
        req.put(KEY_PURPOSE, HelperUtil.isBlank(purpose) ? PURPOSE_LOGIN : purpose);
        return sendOtp(req);
    }

    public Map<String, Object> sendOtp(Map<String, Object> req) {
        OtpRequest parsed = parseOtpRequest(req);
        validateSendOtpInput(parsed);

        if (HelperUtil.isBlank(parsed.emailInput()) && HelperUtil.isBlank(parsed.phoneInput())) {
            throw new ApiException("Please enter your mobile number, email ID, or unique patient ID");
        }
        Map<String, Object> user = findUserByContact(parsed.emailInput(), parsed.phoneInput());
        if (!user.isEmpty() && HelperUtil.toInt(user.get(KEY_IS_ACTIVE), 0) == 0) {
            throw new ApiException(ERR_ACCOUNT_INACTIVE);
        }

        String targetEmail = resolveTargetEmail(parsed.emailInput(), user);
        String targetPhone = resolveTargetPhone(parsed.phoneInput(), user);
        String dispatchEmail = (targetEmail != null && !targetEmail.endsWith(OTP_LOCAL_DOMAIN)) ? targetEmail : null;
        String storedEmail = targetEmail != null ? targetEmail : "";

        String code = HelperUtil.generateOtp(6);
        jdbc.update("""
                INSERT INTO otp_codes (id, email, phone, code, purpose, expires_at, consumed, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 0, ?)
                """, HelperUtil.generateId("OTP"), storedEmail, targetPhone, code, parsed.purpose(),
                HelperUtil.nowUtcPlusSeconds(300), HelperUtil.nowUtc());

        String recipientName = resolveRecipientName(user, dispatchEmail, targetPhone);
        Map<String, Object> dispatchResult = otpNotificationService.dispatchOtp(dispatchEmail, targetPhone, code, recipientName);
        String targetDesc = buildDeliveryTargetSummary(dispatchEmail, targetPhone);
        logOtpRequest(user, recipientName, parsed.purpose(), targetDesc);

        boolean liveSent = Boolean.TRUE.equals(dispatchResult.get("liveSent"));
        if (requireLiveOtpDelivery && !liveSent) {
            throw new ApiException(503,
                    "OTP could not be delivered to your phone or email because SMTP / SMS credentials are not configured on the server yet.");
        }

        return buildSendOtpResponse(code, targetDesc, dispatchResult, liveSent, dispatchEmail, targetPhone, parsed.patientId(), parsed.patientName());
    }

    public Map<String, Object> verifyOtp(String email, String code, String purpose) {
        Map<String, Object> req = new LinkedHashMap<>();
        req.put(KEY_EMAIL, email == null ? "" : email);
        req.put("code", code == null ? "" : code);
        req.put(KEY_PURPOSE, HelperUtil.isBlank(purpose) ? PURPOSE_LOGIN : purpose);
        return verifyOtp(req);
    }

    public Map<String, Object> verifyOtp(Map<String, Object> req) {
        OtpRequest parsed = parseOtpRequest(req);
        if ((HelperUtil.isBlank(parsed.emailInput()) && HelperUtil.isBlank(parsed.phoneInput())) || HelperUtil.isBlank(parsed.code())) {
            throw new ApiException("Mobile number or email ID and 6-digit verification code are required");
        }

        Map<String, Object> matchedOtp = findMatchingOtp(parsed);
        if (matchedOtp.isEmpty()) {
            throw new ApiException(401, "Invalid or expired verification code. Please request a new code.");
        }
        jdbc.update("UPDATE otp_codes SET consumed = 1 WHERE id = ?", matchedOtp.get("id"));

        String resolvedEmail = firstNonBlank(HelperUtil.strOrNull(matchedOtp, KEY_EMAIL), parsed.emailInput());
        String resolvedPhone = firstNonBlank(HelperUtil.strOrNull(matchedOtp, KEY_PHONE), parsed.phoneInput());

        Map<String, Object> user = findUserByContact(resolvedEmail, resolvedPhone);
        if (user.isEmpty()) {
            if (!PURPOSE_LOGIN.equals(parsed.purpose())) {
                return Map.of(KEY_SUCCESS, true, "verified", true, KEY_MESSAGE, "OTP verified successfully");
            }
            user = autoProvisionOtpPatient(
                    resolvedEmail != null ? resolvedEmail : "",
                    resolvedPhone != null ? resolvedPhone : "",
                    parsed.patientId(),
                    parsed.patientName()
            );
        }

        if (HelperUtil.toInt(user.get(KEY_IS_ACTIVE), 0) == 0) {
            throw new ApiException(401, ERR_ACCOUNT_INACTIVE);
        }

        String token = buildToken(user);
        audit.log(String.valueOf(user.get("id")), String.valueOf(user.get("name")), String.valueOf(user.get("role")),
                "USER_OTP_LOGIN", "auth", USER_PREFIX + user.get(KEY_EMAIL) + " logged in via OTP verification", LOCAL_IP);

        return Map.of(KEY_TOKEN, token, "user", stripPassword(user), KEY_MESSAGE, "Logged in successfully via OTP verification");
    }

    public Map<String, Object> getBiometricChallenge(String email) {
        return Map.of(
                "challenge", HelperUtil.generateBiometricChallenge(),
                "rp", Map.of("name", "Metropolitan Hospital HealthTech", "id", "localhost"),
                "user", Map.of(KEY_EMAIL, email != null ? email : "")
        );
    }

    public Map<String, Object> loginWithBiometric(String email, String credentialId) {
        if (!allowLegacyBiometric) {
            throw new ApiException(501, "Biometric login requires cryptographic WebAuthn assertion verification. Please sign in with password or OTP.");
        }
        if (HelperUtil.isBlank(email)) throw new ApiException("Email is required for biometric authentication");
        String cleanEmail = email.toLowerCase().trim();

        List<Map<String, Object>> users = jdbc.queryForList(SQL_USER_BY_EMAIL, cleanEmail);
        if (users.isEmpty()) throw new ApiException(401, "No account found matching email '" + email + "'");
        Map<String, Object> user = users.get(0);
        if (HelperUtil.toInt(user.get(KEY_IS_ACTIVE), 0) == 0) {
            throw new ApiException(401, ERR_ACCOUNT_INACTIVE);
        }

        String userId = String.valueOf(user.get("id"));
        List<Map<String, Object>> creds = jdbc.queryForList("SELECT * FROM biometric_credentials WHERE user_id = ?", userId);
        if (creds.isEmpty()) {
            String bioId = HelperUtil.generateId("BIO");
            String cred = HelperUtil.isBlank(credentialId) ? "fp-" + userId : credentialId;
            jdbc.update("""
                    INSERT INTO biometric_credentials (id, user_id, credential_id, device_name, created_at)
                    VALUES (?, ?, ?, 'Touch ID / Fingerprint Biometric Sensor', ?)
                    """, bioId, userId, cred, HelperUtil.nowUtc());
        }

        String token = buildToken(user);
        audit.log(userId, String.valueOf(user.get("name")), String.valueOf(user.get("role")),
                "USER_BIOMETRIC_LOGIN", "auth", USER_PREFIX + user.get(KEY_EMAIL) + " authenticated via Touch ID / Fingerprint sensor", LOCAL_IP);

        return Map.of(
                KEY_TOKEN, token,
                "user", stripPassword(user),
                "biometric", Map.of(
                        "verified", true,
                        "method", "Touch ID / Fingerprint Biometric Sensor",
                        "authenticated_at", HelperUtil.nowUtc()
                )
        );
    }

    public Map<String, Object> registerBiometric(String userId, Map<String, Object> data) {
        Map<String, Object> user = getUserById(userId);
        if (user.isEmpty()) throw new ApiException(404, ERR_USER_NOT_FOUND);

        String bioId = HelperUtil.generateId("BIO");
        String credId = HelperUtil.str(data, "credentialId", "fp-" + userId + "-" + (System.currentTimeMillis() % 10000));
        String deviceName = HelperUtil.str(data, "deviceName", "Touch ID / Fingerprint Sensor");
        String now = HelperUtil.nowUtc();

        jdbc.update("DELETE FROM biometric_credentials WHERE credential_id = ? OR id = ?", credId, bioId);
        jdbc.update("""
                INSERT INTO biometric_credentials (id, user_id, credential_id, device_name, created_at)
                VALUES (?, ?, ?, ?, ?)
                """, bioId, userId, credId, deviceName, now);

        audit.log(userId, String.valueOf(user.get("name")), String.valueOf(user.get("role")),
                "BIOMETRIC_ENROLLED", "auth", "Enrolled biometric fingerprint sensor (" + deviceName + ") for " + user.get(KEY_EMAIL), LOCAL_IP);

        return Map.of(
                KEY_SUCCESS, true,
                KEY_MESSAGE, "Fingerprint biometric sensor enrolled successfully",
                "credential", Map.of("id", bioId, "deviceName", deviceName, "enrolled_at", now)
        );
    }

    private void linkOrCreatePatient(String userId, String email, String name, String phone, String now) {
        List<Map<String, Object>> existingPats = jdbc.queryForList("SELECT id FROM patients WHERE LOWER(email) = LOWER(?)", email);
        if (!existingPats.isEmpty()) {
            jdbc.update("UPDATE patients SET user_id = ? WHERE id = ?", userId, existingPats.get(0).get("id"));
            return;
        }
        String patId = HelperUtil.generateId("PAT");
        String[] parts = name.split("\\s+", 2);
        String firstName = parts.length > 0 ? parts[0] : name;
        String lastName = parts.length > 1 ? parts[1] : "Patient";
        jdbc.update("""
                INSERT INTO patients (id, user_id, first_name, last_name, name, date_of_birth, gender, phone, email, status, created_at)
                VALUES (?, ?, ?, ?, ?, '1990-01-01', 'Other', ?, ?, 'outpatient', ?)
                """, patId, userId, firstName, lastName, name, phone, email, now);
        billingService.createRegistrationInvoice(patId);
    }

    private OtpRequest parseOtpRequest(Map<String, Object> req) {
        String identifier = HelperUtil.str(req, "identifier", "").trim();
        String emailInput = HelperUtil.str(req, KEY_EMAIL, "").trim();
        String phoneInput = HelperUtil.str(req, KEY_PHONE, "").trim();
        String code = HelperUtil.str(req, "code", "").trim();
        String purpose = HelperUtil.str(req, KEY_PURPOSE, PURPOSE_LOGIN).trim();
        if (HelperUtil.isBlank(purpose)) {
            purpose = PURPOSE_LOGIN;
        }

        String patientId = null;
        String patientName = null;
        if (looksLikePatientId(identifier)) {
            List<Map<String, Object>> pats = jdbc.queryForList(
                    "SELECT id, user_id, name, email, phone FROM patients WHERE LOWER(id) = LOWER(?)", identifier);
            if (pats.isEmpty()) {
                throw new ApiException(404, "No registered patient found with Unique ID '" + identifier + "'");
            }
            Map<String, Object> pat = pats.get(0);
            patientId = HelperUtil.strOrNull(pat, "id");
            patientName = HelperUtil.strOrNull(pat, "name");
            String patEmail = HelperUtil.strOrNull(pat, KEY_EMAIL);
            String patPhone = HelperUtil.strOrNull(pat, KEY_PHONE);
            if (HelperUtil.isBlank(emailInput) && !HelperUtil.isBlank(patEmail)) emailInput = patEmail;
            if (HelperUtil.isBlank(phoneInput) && !HelperUtil.isBlank(patPhone)) phoneInput = patPhone;
            if (HelperUtil.isBlank(emailInput) && HelperUtil.isBlank(phoneInput)) {
                throw new ApiException("Patient '" + patientId + "' has no email or mobile number on file. Please update patient contact details.");
            }
        } else if (!HelperUtil.isBlank(identifier)) {
            if (looksLikeEmail(identifier) && HelperUtil.isBlank(emailInput)) {
                emailInput = identifier;
            } else if (!looksLikeEmail(identifier) && HelperUtil.isBlank(phoneInput)) {
                phoneInput = identifier;
            }
        }
        return new OtpRequest(emailInput, phoneInput, purpose, code, patientId, patientName);
    }

    private static boolean looksLikePatientId(String value) {
        return value != null && value.trim().matches("(?i)^PAT-[A-Z0-9-]+$");
    }

    private void validateSendOtpInput(OtpRequest parsed) {
        if (HelperUtil.isBlank(parsed.emailInput()) && HelperUtil.isBlank(parsed.phoneInput())) {
            throw new ApiException("Please enter your mobile number, email ID, or unique patient ID");
        }
        if (!HelperUtil.isBlank(parsed.emailInput()) && !looksLikeEmail(parsed.emailInput())) {
            throw new ApiException("Please enter a valid email address");
        }
        if (!HelperUtil.isBlank(parsed.phoneInput()) && normalizePhoneDigits(parsed.phoneInput()).length() < 7) {
            throw new ApiException("Please enter a valid mobile number (at least 7 digits)");
        }
    }

    private String resolveTargetEmail(String emailInput, Map<String, Object> user) {
        if (!HelperUtil.isBlank(emailInput)) {
            return emailInput.toLowerCase().trim();
        }
        String accountEmail = user.isEmpty() ? null : HelperUtil.strOrNull(user, KEY_EMAIL);
        return accountEmail != null ? accountEmail.toLowerCase().trim() : null;
    }

    private String resolveTargetPhone(String phoneInput, Map<String, Object> user) {
        if (!HelperUtil.isBlank(phoneInput)) {
            return phoneInput.trim();
        }
        return user.isEmpty() ? null : HelperUtil.strOrNull(user, KEY_PHONE);
    }

    private String resolveRecipientName(Map<String, Object> user, String dispatchEmail, String targetPhone) {
        if (!user.isEmpty()) {
            return String.valueOf(user.get("name"));
        }
        return !HelperUtil.isBlank(dispatchEmail) ? dispatchEmail : targetPhone;
    }

    private void logOtpRequest(Map<String, Object> user, String recipientName, String purpose, String targetDesc) {
        String userId = user.isEmpty() ? null : String.valueOf(user.get("id"));
        String role = user.isEmpty() ? "guest" : String.valueOf(user.get("role"));
        audit.log(userId, recipientName, role, "OTP_REQUESTED", "auth",
                "OTP generated for " + purpose + " (" + targetDesc + ")", LOCAL_IP);
    }

    private Map<String, Object> buildSendOtpResponse(
            String code,
            String targetDesc,
            Map<String, Object> dispatchResult,
            boolean liveSent,
            String dispatchEmail,
            String targetPhone,
            String patientId,
            String patientName
    ) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put(KEY_SUCCESS, true);
        res.put(KEY_MESSAGE, "Verification code sent to " + targetDesc);
        if (exposeOtpCode || !liveSent) {
            res.put("code", code);
        }
        res.put("demoMode", !liveSent);
        res.put("liveSent", liveSent);
        res.put("channels", dispatchResult.get("channels"));
        res.put("expires_in_seconds", 300);
        res.put(KEY_EMAIL, dispatchEmail);
        res.put(KEY_PHONE, targetPhone);
        res.put("emailMask", dispatchEmail != null ? maskEmail(dispatchEmail) : null);
        res.put("phoneMask", targetPhone != null ? maskPhone(targetPhone) : null);
        if (patientId != null) res.put("patientId", patientId);
        if (patientName != null) res.put("patientName", patientName);
        return res;
    }

    private Map<String, Object> findMatchingOtp(OtpRequest parsed) {
        List<Map<String, Object>> candidates = jdbc.queryForList("""
                SELECT * FROM otp_codes
                WHERE code = ? AND purpose = ? AND consumed = 0 AND expires_at > ?
                ORDER BY created_at DESC
                """, parsed.code(), parsed.purpose(), HelperUtil.nowUtc());
        for (Map<String, Object> row : candidates) {
            if (matchesOtpContact(row, parsed.emailInput(), parsed.phoneInput())) {
                return row;
            }
        }
        return Map.of();
    }

    private boolean matchesOtpContact(Map<String, Object> row, String emailInput, String phoneInput) {
        String rowEmail = HelperUtil.strOrNull(row, KEY_EMAIL);
        String rowPhone = HelperUtil.strOrNull(row, KEY_PHONE);
        boolean emailMatch = !HelperUtil.isBlank(emailInput) && !HelperUtil.isBlank(rowEmail)
                && rowEmail.equalsIgnoreCase(emailInput);
        boolean phoneMatch = !HelperUtil.isBlank(phoneInput) && !HelperUtil.isBlank(rowPhone)
                && phonesMatch(phoneInput, rowPhone);
        return emailMatch || phoneMatch;
    }

    private static String firstNonBlank(String primary, String fallback) {
        return !HelperUtil.isBlank(primary) ? primary : fallback;
    }

    private Map<String, Object> findUserByContact(String email, String phone) {
        if (!HelperUtil.isBlank(email)) {
            List<Map<String, Object>> byEmail = jdbc.queryForList(SQL_USER_BY_EMAIL, email.trim());
            if (!byEmail.isEmpty()) {
                return byEmail.get(0);
            }
        }
        if (!HelperUtil.isBlank(phone)) {
            List<Map<String, Object>> allWithPhone = jdbc.queryForList("SELECT * FROM users WHERE phone IS NOT NULL AND phone <> ''");
            for (Map<String, Object> candidate : allWithPhone) {
                if (phonesMatch(phone, HelperUtil.strOrNull(candidate, KEY_PHONE))) {
                    return candidate;
                }
            }
        }
        return Map.of();
    }

    private Map<String, Object> autoProvisionOtpPatient(String email, String phone, String knownPatientId, String knownPatientName) {
        String safeEmail = email != null ? email.trim() : "";
        String safePhone = phone != null ? phone.trim() : "";
        String digits = normalizePhoneDigits(safePhone);
        String cleanEmail = !safeEmail.isBlank()
                ? safeEmail.toLowerCase()
                : "patient." + (knownPatientId != null ? knownPatientId.toLowerCase() : digits) + OTP_LOCAL_DOMAIN;

        String displayName;
        if (!HelperUtil.isBlank(knownPatientName)) {
            displayName = knownPatientName.trim();
        } else if (!safeEmail.isBlank() && !cleanEmail.endsWith(OTP_LOCAL_DOMAIN)) {
            String localPart = cleanEmail.substring(0, cleanEmail.indexOf('@')).replaceAll("[._-]+", " ").trim();
            displayName = localPart.isEmpty() ? "Patient User" : capitalizeWords(localPart);
        } else {
            String tail = digits.length() >= 4 ? digits.substring(digits.length() - 4) : digits;
            displayName = "Patient " + tail;
        }

        String userId = HelperUtil.generateId("USR");
        String passwordHash = ScryptUtil.hashPassword(HelperUtil.generateId("OTP") + "-pass");
        String now = HelperUtil.nowUtc();

        jdbc.update("""
                INSERT INTO users (id, email, password_hash, name, role, phone, is_active, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'patient', ?, 1, ?, ?)
                """, userId, cleanEmail, passwordHash, displayName, safePhone, now, now);

        if (!HelperUtil.isBlank(knownPatientId)) {
            jdbc.update("UPDATE patients SET user_id = ? WHERE id = ?", userId, knownPatientId);
        } else {
            linkOrCreatePatient(userId, cleanEmail, displayName, safePhone, now);
        }
        List<Map<String, Object>> created = jdbc.queryForList(SQL_USER_BY_ID, userId);
        return created.get(0);
    }

    private static boolean looksLikeEmail(String value) {
        if (value == null) {
            return false;
        }
        int at = value.indexOf('@');
        return at >= 1 && at < value.length() - 1;
    }

    private static String normalizePhoneDigits(String phone) {
        if (phone == null) return "";
        return phone.replaceAll("\\D", "");
    }

    private static boolean phonesMatch(String a, String b) {
        String da = normalizePhoneDigits(a);
        String db = normalizePhoneDigits(b);
        if (da.isEmpty() || db.isEmpty()) return false;
        if (da.equals(db)) return true;
        if (da.length() >= 10 && db.length() >= 10) {
            return da.substring(da.length() - 10).equals(db.substring(db.length() - 10));
        }
        return false;
    }

    private static String maskEmail(String email) {
        if (email == null || email.isBlank()) return null;
        int at = email.indexOf('@');
        if (at <= 1) return email;
        String local = email.substring(0, at);
        String domain = email.substring(at);
        return local.charAt(0) + "***" + (local.length() > 2 ? local.charAt(local.length() - 1) : "") + domain;
    }

    private static String maskPhone(String phone) {
        if (phone == null || phone.isBlank()) return null;
        String trimmed = phone.trim();
        String digits = trimmed.replaceAll("\\D", "");
        if (digits.length() < 4) return trimmed;
        String last4 = digits.substring(digits.length() - 4);
        int parenClose = trimmed.indexOf(')');
        if (trimmed.contains("(") && parenClose > 0 && parenClose + 1 < trimmed.length()) {
            String prefix = trimmed.substring(0, parenClose + 1).trim();
            return prefix + " ***-" + last4;
        }
        return "***-***-" + last4;
    }

    private static String buildDeliveryTargetSummary(String email, String phone) {
        boolean hasEmail = !HelperUtil.isBlank(email);
        boolean hasPhone = !HelperUtil.isBlank(phone);
        if (hasEmail && hasPhone) return email + " & " + phone;
        if (hasEmail) return email;
        return phone != null ? phone : "";
    }

    private static String capitalizeWords(String input) {
        StringBuilder sb = new StringBuilder();
        for (String part : input.trim().split("\\s+")) {
            if (part.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(part.charAt(0)));
            if (part.length() > 1) sb.append(part.substring(1).toLowerCase());
        }
        return sb.toString();
    }

    private String buildToken(Map<String, Object> user) {
        Map<String, Object> claims = new LinkedHashMap<>();
        claims.put("id", user.get("id"));
        claims.put(KEY_EMAIL, user.get(KEY_EMAIL));
        claims.put("name", user.get("name"));
        claims.put("role", user.get("role"));
        return jwtUtil.generateToken(claims);
    }

    private Map<String, Object> stripPassword(Map<String, Object> user) {
        Map<String, Object> safe = new LinkedHashMap<>(user);
        safe.remove(KEY_PASSWORD_HASH);
        return safe;
    }
}
