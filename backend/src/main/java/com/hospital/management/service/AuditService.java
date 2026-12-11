package com.hospital.management.service;

import com.hospital.management.security.AuthUser;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AuditService {

    private final JdbcTemplate jdbc;

    public AuditService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void log(AuthUser user, String action, String module, String details) {
        log(user != null ? user.id() : null,
                user != null ? user.name() : "System",
                user != null ? user.role() : "system",
                action, module, details, "127.0.0.1");
    }

    public void log(String userId, String userName, String userRole, String action, String module, String details, String ip) {
        try {
            String id = HelperUtil.generateId("LOG");
            jdbc.update("""
                    INSERT INTO audit_logs (id, user_id, user_name, user_role, action, module, details, ip_address, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    id,
                    userId,
                    userName != null ? userName : "System",
                    userRole != null ? userRole : "system",
                    action,
                    module != null ? module : "core",
                    details != null ? details : "",
                    ip != null ? ip : "127.0.0.1",
                    HelperUtil.nowUtc()
            );
        } catch (Exception ignored) {
            // Do not fail primary clinical workflow on audit write error
        }
    }
}
