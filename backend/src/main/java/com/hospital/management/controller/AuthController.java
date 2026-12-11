package com.hospital.management.controller;

import com.hospital.management.security.ApiException;
import com.hospital.management.security.AuthUser;
import com.hospital.management.service.AuthService;
import com.hospital.management.service.HelperUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public Map<String, Object> login(@RequestBody Map<String, Object> body) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Logged in successfully");
        res.putAll(authService.login(HelperUtil.str(body, "email", ""), HelperUtil.str(body, "password", "")));
        return res;
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@RequestBody Map<String, Object> body) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Account registered successfully");
        res.putAll(authService.register(body));
        return ResponseEntity.status(201).body(res);
    }

    @GetMapping("/me")
    public Map<String, Object> getMe(HttpServletRequest req) {
        AuthUser user = AuthUser.fromRequest(req);
        if (user == null) throw new ApiException(401, "Unauthorized");
        return Map.of("success", true, "user", authService.getUserById(user.id()));
    }

    @PutMapping("/profile")
    public Map<String, Object> updateProfile(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        AuthUser user = AuthUser.fromRequest(req);
        return Map.of("success", true, "message", "Profile updated successfully", "user", authService.updateProfile(user.id(), body));
    }

    @PostMapping("/change-password")
    public Map<String, Object> changePassword(HttpServletRequest req, @RequestBody Map<String, Object> body) {
        AuthUser user = AuthUser.fromRequest(req);
        return authService.changePassword(user.id(), HelperUtil.str(body, "oldPassword", ""), HelperUtil.str(body, "newPassword", ""));
    }

    @PostMapping("/otp/send")
    public Map<String, Object> sendOtp(@RequestBody Map<String, Object> body) {
        return authService.sendOtp(HelperUtil.str(body, "email", ""), HelperUtil.str(body, "purpose", "login"));
    }

    @PostMapping("/otp/verify")
    public Map<String, Object> verifyOtp(@RequestBody Map<String, Object> body) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.putAll(authService.verifyOtp(HelperUtil.str(body, "email", ""), HelperUtil.str(body, "code", ""), HelperUtil.str(body, "purpose", "login")));
        return res;
    }

    @PostMapping("/biometric/challenge")
    public Map<String, Object> biometricChallenge(@RequestBody(required = false) Map<String, Object> body) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.putAll(authService.getBiometricChallenge(body != null ? HelperUtil.str(body, "email", "") : ""));
        return res;
    }

    @PostMapping("/biometric/login")
    public Map<String, Object> loginWithBiometric(@RequestBody Map<String, Object> body) {
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("success", true);
        res.put("message", "Authenticated with Fingerprint / Touch ID successfully");
        res.putAll(authService.loginWithBiometric(HelperUtil.str(body, "email", ""), HelperUtil.str(body, "credentialId", "touch-id-default")));
        return res;
    }

    @PostMapping("/biometric/register")
    public Map<String, Object> registerBiometric(HttpServletRequest req, @RequestBody(required = false) Map<String, Object> body) {
        AuthUser user = AuthUser.fromRequest(req);
        return authService.registerBiometric(user.id(), body != null ? body : Map.of());
    }
}
