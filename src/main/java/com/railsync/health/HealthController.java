package com.railsync.health;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/health")
public class HealthController {
    private final JdbcTemplate jdbc;

    public HealthController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    Map<String, Object> health() {
        return Map.of("status", "UP", "service", "railsync", "timestamp", Instant.now());
    }

    @GetMapping("/ready")
    Map<String, Object> ready() {
        jdbc.queryForObject("SELECT 1", Integer.class);
        return Map.of("status", "READY", "database", "UP", "timestamp", Instant.now());
    }
}
