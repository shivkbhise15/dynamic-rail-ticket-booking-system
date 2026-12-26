package com.railsync.identity;

import com.railsync.api.ApiException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class AuthService {
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(JdbcTemplate jdbc, PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager, JwtService jwtService) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        UUID userId = UUID.randomUUID();
        try {
            jdbc.update("INSERT INTO user_account (id, email, password_hash, role) VALUES (?, ?, ?, 'PASSENGER')",
                    userId, email, passwordEncoder.encode(request.password()));
        } catch (DataIntegrityViolationException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_ALREADY_REGISTERED", "An account with this email already exists.");
        }
        jdbc.update("INSERT INTO passenger_profile (id, user_id, full_name) VALUES (?, ?, ?)",
                UUID.randomUUID(), userId, request.fullName().trim());
        return tokenFor(email);
    }

    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.email());
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, request.password()));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        return tokenFor(email);
    }

    public UserProfile profile(String email) {
        List<UserProfile> rows = jdbc.query("""
                SELECT u.id, u.email, p.full_name, u.role
                FROM user_account u LEFT JOIN passenger_profile p ON p.user_id = u.id
                WHERE u.email = ? AND u.active = TRUE
                """, (rs, rowNum) -> new UserProfile(rs.getObject("id", UUID.class), rs.getString("email"),
                rs.getString("full_name"), rs.getString("role")), email);
        if (rows.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "ACCOUNT_NOT_FOUND", "Account was not found.");
        return rows.getFirst();
    }

    private AuthResponse tokenFor(String email) {
        return new AuthResponse("Bearer", jwtService.issue(email), jwtService.lifetimeSeconds(), profile(email));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
