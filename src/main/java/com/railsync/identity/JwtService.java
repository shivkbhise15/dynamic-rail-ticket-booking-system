package com.railsync.identity;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

@Service
public class JwtService {
    private final SecretKey key;
    private final Duration tokenLifetime;

    public JwtService(@Value("${railsync.security.jwt-secret}") String secret,
                      @Value("${railsync.security.token-lifetime}") Duration tokenLifetime) {
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) throw new IllegalStateException("RAILSYNC_JWT_SECRET must be at least 32 bytes");
        this.key = Keys.hmacShaKeyFor(bytes);
        this.tokenLifetime = tokenLifetime;
    }

    public String issue(String username) {
        Instant now = Instant.now();
        return Jwts.builder().subject(username).issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(tokenLifetime))).signWith(key).compact();
    }

    public String verifyAndGetUsername(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload().getSubject();
    }

    public long lifetimeSeconds() { return tokenLifetime.toSeconds(); }
}
