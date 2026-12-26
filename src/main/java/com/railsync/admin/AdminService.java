package com.railsync.admin;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AdminService {
    private final JdbcTemplate jdbc;

    public AdminService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public AdminSummary summary() {
        long users = count("SELECT count(*) FROM user_account WHERE active = TRUE");
        long trains = count("SELECT count(*) FROM train WHERE active = TRUE");
        long seats = count("SELECT count(*) FROM seat");
        long bookings = count("SELECT count(*) FROM booking");
        long held = count("SELECT count(*) FROM booking WHERE status IN ('HELD','PENDING_PAYMENT')");
        long confirmed = count("SELECT count(*) FROM booking WHERE status = 'CONFIRMED'");
        long payments = count("SELECT count(*) FROM payment");
        List<AdminSummary.RecentBooking> recent = jdbc.query("""
                SELECT t.train_number, b.journey_date, b.status, u.email, b.created_at
                FROM booking b JOIN train t ON t.id = b.train_id JOIN user_account u ON u.id = b.user_id
                ORDER BY b.created_at DESC LIMIT 20
                """, (rs, rowNum) -> new AdminSummary.RecentBooking(rs.getString("train_number"),
                rs.getDate("journey_date").toString(), rs.getString("status"), rs.getString("email"),
                rs.getTimestamp("created_at").toInstant()));
        return new AdminSummary(users, trains, seats, bookings, held, confirmed, payments, recent);
    }

    private long count(String sql) { return jdbc.queryForObject(sql, Long.class); }
}
