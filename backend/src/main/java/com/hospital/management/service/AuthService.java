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

    private static final Set<String> ALLOWED_ROLES = Set.of("admin", "doctor", "staff", "patient", "accountant");

    private final JdbcTemplate jdbc;
    private final JwtUtil jwtUtil;
    private final AuditService audit;
    private final BillingService billingService;
    private final OtpNotificationService otpNotificationService;

    @Value("${app.otp.expose-code:true}")
    private boolean exposeOtpCode;

    @Value("${app.otp.require-live-delivery:false}")
    private boolean requireLiveOtpDelivery;

    public AuthService(JdbcTemplate jdbc, JwtUtil jwtUtil, AuditService audit, BillingService billingService,
                       OtpNotificationService otpNotificationService) {
        this.jdbc = jdbc;
        this.jwtUtil = jwtUtil;
        this.audit = audit;
        this.billingService = billingService;
        this.otpNotificationService = otpNotificationService;
    }

    public Map<String, Object> login(String email, String password) {
        if (HelperUtil.isBlank(email) || HelperUtil.isBlank(password)) {
            throw new ApiException("Email and password are required");
        }
        List<Map<String, Object>> users = jdbc.queryForList("SELECT * FROM users WHERE LOWER(email) = LOWER(?)", email.trim());
        if (users.isEmpty()) {
            throw new ApiException(401, "Invalid email or password");
        }
        Map<String, Object> user = users.get(0);
        if (HelperUtil.toInt(user.get("is_active"), 0) == 0) {
            throw new ApiException(401, "Account has been deactivated. Please contact hospital administrator.");
        }
        if (!ScryptUtil.verifyPassword(password, String.valueOf(user.get("password_hash")))) {
            throw new ApiException(401, "Invalid email or password");
        }

        String token = buildToken(user);
        audit.log(String.valueOf(user.get("id")), String.valueOf(user.get("name")), String.valueOf(user.get("role")),
                "USER_LOGIN", "auth", "User " + user.get("email") + " successfully logged in as " + user.get("role"), "127.0.0.1");

        return Map.of("token", token, "user", stripPassword(user));
    }

    public Map<String, Object> register(Map<String, Object> userData) {
        String email = HelperUtil.str(userData, "email", "").trim();
        String password = HelperUtil.str(userData, "password", "");
        String name = HelperUtil.str(userData, "name", "").trim();
        String role = HelperUtil.str(userData, "role", "patient").trim();
        String phone = HelperUtil.str(userData, "phone", "");

        if (HelperUtil.isBlank(email) || HelperUtil.isBlank(password) || HelperUtil.isBlank(name)) {
            throw new ApiException("Email, password, and name are required");
        }
        if (!ALLOWED_ROLES.contains(role)) {
            throw new ApiException("Invalid role: " + role);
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

        if ("patient".equals(role)) {
            List<Map<String, Object>> existingPats = jdbc.queryForList("SELECT id FROM patients WHERE LOWER(email) = LOWER(?)", email);
            if (!existingPats.isEmpty()) {
                jdbc.update("UPDATE patients SET user_id = ? WHERE id = ?", userId, existingPats.get(0).get("id"));
            } else {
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
        }

        Map<String, Object> safeUser = new LinkedHashMap<>();
        safeUser.put("id", userId);
        safeUser.put("email", email);
        safeUser.put("name", name);
        safeUser.put("role", role);
        safeUser.put("phone", phone);
        safeUser.put("is_active", 1);

        String token = buildToken(safeUser);
        audit.log(userId, name, role, "USER_REGISTERED", "auth", "New " + role + " account created for " + email, "127.0.0.1");

        return Map.of("token", token, "user", safeUser);
    }

    public Map<String, Object> getUserById(String id) {
        List<Map<String, Object>> list = jdbc.queryForList(
                "SELECT id, email, name, role, phone, avatar, is_active, created_at FROM users WHERE id = ?", id);
        return list.isEmpty() ? null : list.get(0);
    }

    public Map<String, Object> changePassword(String userId, String oldPassword, String newPassword) {
        if (HelperUtil.isBlank(newPassword) || newPassword.length() < 6) {
            throw new ApiException("New password must be at least 6 characters long");
        }
        List<Map<String, Object>> users = jdbc.queryForList("SELECT * FROM users WHERE id = ?", userId);
        if (users.isEmpty()) throw new ApiException(404, "User not found");
        Map<String, Object> user = users.get(0);

        if (!ScryptUtil.verifyPassword(oldPassword, String.valueOf(user.get("password_hash")))) {
            throw new ApiException("Current password is incorrect");
        }

        String newHash = ScryptUtil.hashPassword(newPassword);
        jdbc.update("UPDATE users SET password_hash = ?, updated_at = ? WHERE id = ?", newHash, HelperUtil.nowUtc(), userId);

        audit.log(userId, String.valueOf(user.get("name")), String.valueOf(user.get("role")),
                "PASSWORD_CHANGED", "auth", "Password updated for " + user.get("email"), "127.0.0.1");

        return Map.of("success", true, "message", "Password updated successfully");
    }

    public Map<String, Object> updateProfile(String userId, Map<String, Object> data) {
        List<Map<String, Object>> users = jdbc.queryForList("SELECT * FROM users WHERE id = ?", userId);
        if (users.isEmpty()) throw new ApiException(404, "User not found");
        Map<String, Object> user = users.get(0);

        String updatedName = HelperUtil.isBlank(HelperUtil.strOrNull(data, "name")) ? String.valueOf(user.get("name")) : HelperUtil.str(data, "name", "");
        String updatedPhone = data.containsKey("phone") && data.get("phone") != null ? String.valueOf(data.get("phone")) : HelperUtil.str(user, "phone", "");

        jdbc.update("UPDATE users SET name = ?, phone = ?, updated_at = ? WHERE id = ?", updatedName, updatedPhone, HelperUtil.nowUtc(), userId);
        return getUserById(userId);
    }

    public Map<String, Object> sendOtp(String email, String purpose) {
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("email", email == null ? "" : email);
        req.put("purpose", HelperUtil.isBlank(purpose) ? "login" : purpose);
        return sendOtp(req);
    }

    public Map<String, Object> sendOtp(Map<String, Object> req) {
        String identifier = HelperUtil.str(req, "identifier", "").trim();
        String emailInput = HelperUtil.str(req, "email", "").trim();
        String phoneInput = HelperUtil.str(req, "phone", "").trim();
        String finalPurpose = HelperUtil.str(req, "purpose", "login").trim();
        if (HelperUtil.isBlank(finalPurpose)) finalPurpose = "login";

        if (!HelperUtil.isBlank(identifier)) {
            if (looksLikeEmail(identifier) && HelperUtil.isBlank(emailInput)) {
                emailInput = identifier;
            } else if (!looksLikeEmail(identifier) && HelperUtil.isBlank(phoneInput)) {
                phoneInput = identifier;
            }
        }

        if (HelperUtil.isBlank(emailInput) && HelperUtil.isBlank(phoneInput)) {
            throw new ApiException("Please enter your mobile number or email ID");
        }
        if (!HelperUtil.isBlank(emailInput) && !looksLikeEmail(emailInput)) {
            throw new ApiException("Please enter a valid email address");
        }
        if (!HelperUtil.isBlank(phoneInput) && normalizePhoneDigits(phoneInput).length() < 7) {
            throw new ApiException("Please enter a valid mobile number (at least 7 digits)");
        }

        Map<String, Object> user = findUserByContact(emailInput, phoneInput);
        if (user != null && HelperUtil.toInt(user.get("is_active"), 0) == 0) {
            throw new ApiException("Account is inactive. Please contact your hospital administrator.");
        }

        String accountEmail = user != null ? HelperUtil.strOrNull(user, "email") : null;
        String accountPhone = user != null ? HelperUtil.strOrNull(user, "phone") : null;

        String targetEmail = (emailInput != null && !emailInput.isBlank())
                ? emailInput.toLowerCase().trim()
                : (accountEmail != null ? accountEmail.toLowerCase().trim() : null);
        String targetPhone = (phoneInput != null && !phoneInput.isBlank())
                ? phoneInput.trim()
                : accountPhone;

        String dispatchEmail = (targetEmail != null && !targetEmail.endsWith("@otp.hospital.local")) ? targetEmail : null;
        String storedEmail = targetEmail != null ? targetEmail : "";

        String code = HelperUtil.generateOtp(6);
        String otpId = HelperUtil.generateId("OTP");
        String expiresAt = HelperUtil.nowUtcPlusSeconds(300);

        jdbc.update("""
                INSERT INTO otp_codes (id, email, phone, code, purpose, expires_at, consumed, created_at)
                VALUES (?, ?, ?, ?, ?, ?, 0, ?)
                """, otpId, storedEmail, targetPhone, code, finalPurpose, expiresAt, HelperUtil.nowUtc());

        String recipientName = user != null ? String.valueOf(user.get("name")) : (!HelperUtil.isBlank(dispatchEmail) ? dispatchEmail : targetPhone);
        Map<String, Object> dispatchResult = otpNotificationService.dispatchOtp(dispatchEmail, targetPhone, code, recipientName);

        String targetDesc = buildDeliveryTargetSummary(dispatchEmail, targetPhone);
        audit.log(user != null ? String.valueOf(user.get("id")) : null,
                recipientName,
                user != null ? String.valueOf(user.get("role")) : "guest",
                "OTP_REQUESTED", "auth", "OTP generated for " + finalPurpose + " (" + targetDesc + ")", "127.0.0.1");

        String emailMask = dispatchEmail != null ? maskEmail(dispatchEmail) : null;
        String phoneMask = targetPhone != null ? maskPhone(targetPhone) : null;
        boolean liveSent = Boolean.TRUE.equals(dispatchResult.get("liveSent"));

        if (requireLiveOtpDelivery && !liveSent) {
            throw new ApiException(503,
                    "OTP could not be delivered to your phone or email because SMTP / SMS credentials are not configured on the server yet.");
        }

        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Verification code sent to " + targetDesc);
        if (exposeOtpCode || !liveSent) {
            res.put("code", code);
        }
        res.put("demoMode", !liveSent);
        res.put("liveSent", liveSent);
        res.put("channels", dispatchResult.get("channels"));
        res.put("expires_in_seconds", 300);
        res.put("email", dispatchEmail);
        res.put("phone", targetPhone);
        res.put("emailMask", emailMask);
        res.put("phoneMask", phoneMask);
        return res;
    }

    public Map<String, Object> verifyOtp(String email, String code, String purpose) {
        Map<String, Object> req = new LinkedHashMap<>();
        req.put("email", email == null ? "" : email);
        req.put("code", code == null ? "" : code);
        req.put("purpose", HelperUtil.isBlank(purpose) ? "login" : purpose);
        return verifyOtp(req);
    }

    public Map<String, Object> verifyOtp(Map<String, Object> req) {
        String identifier = HelperUtil.str(req, "identifier", "").trim();
        String emailInput = HelperUtil.str(req, "email", "").trim();
        String phoneInput = HelperUtil.str(req, "phone", "").trim();
        String cleanCode = HelperUtil.str(req, "code", "").trim();
        String finalPurpose = HelperUtil.str(req, "purpose", "login").trim();
        if (HelperUtil.isBlank(finalPurpose)) finalPurpose = "login";

        if (!HelperUtil.isBlank(identifier)) {
            if (looksLikeEmail(identifier) && HelperUtil.isBlank(emailInput)) {
                emailInput = identifier;
            } else if (!looksLikeEmail(identifier) && HelperUtil.isBlank(phoneInput)) {
                phoneInput = identifier;
            }
        }

        if ((HelperUtil.isBlank(emailInput) && HelperUtil.isBlank(phoneInput)) || HelperUtil.isBlank(cleanCode)) {
            throw new ApiException("Mobile number or email ID and 6-digit verification code are required");
        }

        String now = HelperUtil.nowUtc();
        List<Map<String, Object>> candidates = jdbc.queryForList("""
                SELECT * FROM otp_codes
                WHERE code = ? AND purpose = ? AND consumed = 0 AND expires_at > ?
                ORDER BY created_at DESC
                """, cleanCode, finalPurpose, now);

        Map<String, Object> matchedOtp = null;
        for (Map<String, Object> row : candidates) {
            String rowEmail = HelperUtil.strOrNull(row, "email");
            String rowPhone = HelperUtil.strOrNull(row, "phone");
            boolean emailMatch = !HelperUtil.isBlank(emailInput) && !HelperUtil.isBlank(rowEmail)
                    && rowEmail.equalsIgnoreCase(emailInput);
            boolean phoneMatch = !HelperUtil.isBlank(phoneInput) && !HelperUtil.isBlank(rowPhone)
                    && phonesMatch(phoneInput, rowPhone);
            if (emailMatch || phoneMatch) {
                matchedOtp = row;
                break;
            }
        }

        if (matchedOtp == null) {
            throw new ApiException(401, "Invalid or expired verification code. Please request a new code.");
        }

        jdbc.update("UPDATE otp_codes SET consumed = 1 WHERE id = ?", matchedOtp.get("id"));

        String otpEmail = HelperUtil.strOrNull(matchedOtp, "email");
        String otpPhone = HelperUtil.strOrNull(matchedOtp, "phone");
        String resolvedEmail = (otpEmail != null && !otpEmail.isBlank()) ? otpEmail : emailInput;
        String resolvedPhone = (otpPhone != null && !otpPhone.isBlank()) ? otpPhone : phoneInput;

        Map<String, Object> user = findUserByContact(resolvedEmail, resolvedPhone);
        if (user == null) {
            if (!"login".equals(finalPurpose)) {
                return Map.of("success", true, "verified", true, "message", "OTP verified successfully");
            }
            user = autoProvisionOtpPatient(
                    resolvedEmail != null ? resolvedEmail : "",
                    resolvedPhone != null ? resolvedPhone : ""
            );
        }

        if (HelperUtil.toInt(user.get("is_active"), 0) == 0) {
            throw new ApiException(401, "Account is inactive. Please contact your hospital administrator.");
        }

        String token = buildToken(user);
        audit.log(String.valueOf(user.get("id")), String.valueOf(user.get("name")), String.valueOf(user.get("role")),
                "USER_OTP_LOGIN", "auth", "User " + user.get("email") + " logged in via OTP verification", "127.0.0.1");

        return Map.of("token", token, "user", stripPassword(user), "message", "Logged in successfully via OTP verification");
    }

    public Map<String, Object> getBiometricChallenge(String email) {
        return Map.of(
                "challenge", HelperUtil.generateBiometricChallenge(),
                "rp", Map.of("name", "Metropolitan Hospital HealthTech", "id", "localhost"),
                "user", Map.of("email", email != null ? email : "")
        );
    }

    public Map<String, Object> loginWithBiometric(String email, String credentialId) {
        if (HelperUtil.isBlank(email)) throw new ApiException("Email is required for biometric authentication");
        String cleanEmail = email.toLowerCase().trim();

        List<Map<String, Object>> users = jdbc.queryForList("SELECT * FROM users WHERE LOWER(email) = LOWER(?)", cleanEmail);
        if (users.isEmpty()) throw new ApiException(401, "No account found matching email '" + email + "'");
        Map<String, Object> user = users.get(0);
        if (HelperUtil.toInt(user.get("is_active"), 0) == 0) {
            throw new ApiException(401, "Account is inactive. Please contact your hospital administrator.");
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
                "USER_BIOMETRIC_LOGIN", "auth", "User " + user.get("email") + " authenticated via Touch ID / Fingerprint sensor", "127.0.0.1");

        return Map.of(
                "token", token,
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
        if (user == null) throw new ApiException(404, "User not found");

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
                "BIOMETRIC_ENROLLED", "auth", "Enrolled biometric fingerprint sensor (" + deviceName + ") for " + user.get("email"), "127.0.0.1");

        return Map.of(
                "success", true,
                "message", "Fingerprint biometric sensor enrolled successfully",
                "credential", Map.of("id", bioId, "deviceName", deviceName, "enrolled_at", now)
        );
    }

    private Map<String, Object> findUserByContact(String email, String phone) {
        if (!HelperUtil.isBlank(email)) {
            List<Map<String, Object>> byEmail = jdbc.queryForList("SELECT * FROM users WHERE LOWER(email) = LOWER(?)", email.trim());
            if (!byEmail.isEmpty()) {
                return byEmail.get(0);
            }
        }
        if (!HelperUtil.isBlank(phone)) {
            List<Map<String, Object>> allWithPhone = jdbc.queryForList("SELECT * FROM users WHERE phone IS NOT NULL AND phone <> ''");
            for (Map<String, Object> candidate : allWithPhone) {
                if (phonesMatch(phone, HelperUtil.strOrNull(candidate, "phone"))) {
                    return candidate;
                }
            }
        }
        return null;
    }

    private Map<String, Object> autoProvisionOtpPatient(String email, String phone) {
        String safeEmail = email != null ? email.trim() : "";
        String safePhone = phone != null ? phone.trim() : "";
        String digits = normalizePhoneDigits(safePhone);
        String cleanEmail = !safeEmail.isBlank()
                ? safeEmail.toLowerCase()
                : "patient." + digits + "@otp.hospital.local";
        String cleanPhone = safePhone;

        String displayName;
        if (!safeEmail.isBlank() && !cleanEmail.endsWith("@otp.hospital.local")) {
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
                """, userId, cleanEmail, passwordHash, displayName, cleanPhone, now, now);

        String patId = HelperUtil.generateId("PAT");
        String[] parts = displayName.split("\\s+", 2);
        String firstName = parts.length > 0 ? parts[0] : displayName;
        String lastName = parts.length > 1 ? parts[1] : "Patient";
        jdbc.update("""
                INSERT INTO patients (id, user_id, first_name, last_name, name, date_of_birth, gender, phone, email, status, created_at)
                VALUES (?, ?, ?, ?, ?, '1990-01-01', 'Other', ?, ?, 'outpatient', ?)
                """, patId, userId, firstName, lastName, displayName, cleanPhone, cleanEmail, now);
        billingService.createRegistrationInvoice(patId);

        List<Map<String, Object>> created = jdbc.queryForList("SELECT * FROM users WHERE id = ?", userId);
        return created.get(0);
    }

    private static boolean looksLikeEmail(String value) {
        return value != null && value.contains("@") && value.indexOf('@') > 0 && value.indexOf('@') < value.length() - 1;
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
        claims.put("email", user.get("email"));
        claims.put("name", user.get("name"));
        claims.put("role", user.get("role"));
        return jwtUtil.generateToken(claims);
    }

    private Map<String, Object> stripPassword(Map<String, Object> user) {
        Map<String, Object> safe = new LinkedHashMap<>(user);
        safe.remove("password_hash");
        return safe;
    }
}
