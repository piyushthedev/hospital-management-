package com.hospital.management.controller;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import com.hospital.management.service.AuthService;
import com.hospital.management.service.HelperUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final String KEY_EMAIL = "email";

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public Map<String, Object> login(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        return ApiResponseUtil.okMerged(
                "Logged in successfully",
                authService.login(HelperUtil.str(body, KEY_EMAIL, ""), HelperUtil.str(body, "password", ""), resolveClientIp(req))
        );
    }

    private static String resolveClientIp(HttpServletRequest req) {
        String remote = req.getRemoteAddr();
        if ("127.0.0.1".equals(remote) || "::1".equals(remote) || "0:0:0:0:0:0:0:1".equals(remote)) {
            String realIp = req.getHeader("X-Real-IP");
            if (!HelperUtil.isBlank(realIp)) {
                return realIp.trim();
            }
        }
        return remote != null ? remote : "127.0.0.1";
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@RequestBody Map<String, Object> body) {
        return ResponseEntity.status(201).body(ApiResponseUtil.okMerged(
                "Account registered successfully",
                authService.register(body)
        ));
    }

    @GetMapping("/me")
    public Map<String, Object> getMe(HttpServletRequest req) {
        AuthUser user = AuthUser.fromRequest(req);
        if (user == null) throw new ApiException(401, "Unauthorized");
        return Map.of(ApiResponseUtil.KEY_SUCCESS, true, "user", authService.getUserById(user.id()));
    }

    @PutMapping("/profile")
    public Map<String, Object> updateProfile(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        AuthUser user = AuthUser.fromRequest(req);
        return Map.of(
                ApiResponseUtil.KEY_SUCCESS, true,
                ApiResponseUtil.KEY_MESSAGE, "Profile updated successfully",
                "user", authService.updateProfile(user.id(), body)
        );
    }

    @PostMapping("/change-password")
    public Map<String, Object> changePassword(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        AuthUser user = AuthUser.fromRequest(req);
        return authService.changePassword(user.id(), HelperUtil.str(body, "oldPassword", ""), HelperUtil.str(body, "newPassword", ""));
    }

    @PostMapping("/otp/send")
    public Map<String, Object> sendOtp(@RequestBody Map<String, Object> body) {
        return authService.sendOtp(body);
    }

    @PostMapping("/otp/verify")
    public Map<String, Object> verifyOtp(@RequestBody Map<String, Object> body) {
        return ApiResponseUtil.okMerged(null, authService.verifyOtp(body));
    }

    @PostMapping("/biometric/challenge")
    public Map<String, Object> biometricChallenge(@RequestBody(required = false) Map<String, Object> body) {
        String email = body != null ? HelperUtil.str(body, KEY_EMAIL, "") : "";
        return ApiResponseUtil.okMerged(null, authService.getBiometricChallenge(email));
    }

    @PostMapping("/biometric/login")
    public Map<String, Object> loginWithBiometric(@RequestBody Map<String, Object> body) {
        return ApiResponseUtil.okMerged(
                "Authenticated with Fingerprint / Touch ID successfully",
                authService.loginWithBiometric(HelperUtil.str(body, KEY_EMAIL, ""), HelperUtil.str(body, "credentialId", "touch-id-default"))
        );
    }

    @PostMapping("/biometric/register")
    public Map<String, Object> registerBiometric(HttpServletRequest req, @RequestBody(required = false) Map<String, Object> body) {
        AuthUser user = AuthUser.fromRequest(req);
        return authService.registerBiometric(user.id(), body != null ? body : Map.of());
    }
}
