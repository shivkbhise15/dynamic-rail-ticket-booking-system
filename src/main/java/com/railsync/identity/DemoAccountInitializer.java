package com.railsync.identity;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class DemoAccountInitializer implements ApplicationRunner {
    private static final UUID DEMO_ACCOUNT_ID = UUID.fromString("40000000-0000-0000-0000-000000000001");
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final String username;
    private final String password;
    private final String adminUsername;
    private final String adminPassword;

    public DemoAccountInitializer(JdbcTemplate jdbc, PasswordEncoder passwordEncoder,
                                  @Value("${railsync.security.demo-username}") String username,
                                  @Value("${railsync.security.demo-password}") String password,
                                  @Value("${railsync.security.admin-username:}") String adminUsername,
                                  @Value("${railsync.security.admin-password:}") String adminPassword) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.username = username;
        this.password = password;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        jdbc.update("""
                INSERT INTO user_account (id, email, password_hash, role, active)
                VALUES (?, ?, ?, 'PASSENGER', TRUE)
                ON CONFLICT (email) DO UPDATE SET password_hash = EXCLUDED.password_hash, active = TRUE
                """, DEMO_ACCOUNT_ID, username, passwordEncoder.encode(password));
        if (adminUsername != null && !adminUsername.isBlank() && adminPassword != null && !adminPassword.isBlank()) {
            jdbc.update("""
                    INSERT INTO user_account (id, email, password_hash, role, active)
                    VALUES (?, ?, ?, 'ADMIN', TRUE)
                    ON CONFLICT (email) DO UPDATE SET password_hash = EXCLUDED.password_hash,
                        role = 'ADMIN', active = TRUE
                    """, UUID.fromString("40000000-0000-0000-0000-000000000002"),
                    adminUsername.trim().toLowerCase(java.util.Locale.ROOT), passwordEncoder.encode(adminPassword));
        }
    }
}
