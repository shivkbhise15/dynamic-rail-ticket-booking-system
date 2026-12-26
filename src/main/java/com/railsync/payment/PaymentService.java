package com.railsync.payment;

import com.railsync.api.ApiException;
import com.railsync.booking.HoldExpiryService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class PaymentService {
    private static final BigDecimal PRICE_PER_PASSENGER = new BigDecimal("100.00");
    private final JdbcTemplate jdbc;
    private final HoldExpiryService expiryService;

    public PaymentService(JdbcTemplate jdbc, HoldExpiryService expiryService) {
        this.jdbc = jdbc;
        this.expiryService = expiryService;
    }

    @Transactional
    public PaymentView initiate(String username, UUID bookingId, String key, SimulatedPaymentOutcome outcome) {
        if (key == null || key.isBlank() || key.trim().length() > 128) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY", "Idempotency-Key must contain 1 to 128 characters.");
        }
        UUID userId = userId(username);
        expiryService.expireDueHolds();
        String fingerprint = fingerprint(bookingId, outcome);
        List<ExistingPayment> prior = jdbc.query("""
                SELECT p.id, p.booking_id, p.request_fingerprint
                FROM payment p JOIN booking b ON b.id = p.booking_id
                WHERE p.idempotency_key = ? AND b.user_id = ?
                """, (rs, rowNum) -> new ExistingPayment(rs.getObject("id", UUID.class),
                rs.getObject("booking_id", UUID.class), rs.getString("request_fingerprint")), key.trim(), userId);
        if (!prior.isEmpty()) {
            ExistingPayment existing = prior.getFirst();
            if (!existing.bookingId().equals(bookingId) || !existing.fingerprint().trim().equals(fingerprint)) {
                throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED", "This payment Idempotency-Key was already used for different details.");
            }
            return view(existing.paymentId(), userId);
        }

        List<UUID> payable = jdbc.query("""
                SELECT id FROM booking WHERE id = ? AND user_id = ?
                  AND status = 'HELD' AND hold_expires_at > now() FOR UPDATE
                """, (rs, rowNum) -> rs.getObject("id", UUID.class), bookingId, userId);
        if (payable.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "BOOKING_NOT_PAYABLE", "Only an active held booking can enter simulated payment.");
        }
        Integer passengerCount = jdbc.queryForObject("SELECT count(*) FROM booking_passenger WHERE booking_id = ?", Integer.class, bookingId);
        UUID paymentId = UUID.randomUUID();
        String providerReference = "SIM-" + UUID.randomUUID();
        BigDecimal amount = PRICE_PER_PASSENGER.multiply(BigDecimal.valueOf(passengerCount));
        Instant now = Instant.now();
        try {
            jdbc.update("""
                    INSERT INTO payment (id, booking_id, idempotency_key, provider_reference,
                                         amount, currency, status, request_fingerprint, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, 'INR', 'PENDING', ?, ?, ?)
                    """, paymentId, bookingId, key.trim(), providerReference, amount, fingerprint,
                    Timestamp.from(now), Timestamp.from(now));
            jdbc.update("""
                    UPDATE booking SET status = 'PENDING_PAYMENT',
                        hold_expires_at = GREATEST(hold_expires_at, now() + interval '5 minutes'), updated_at = now()
                    WHERE id = ? AND status = 'HELD'
                    """, bookingId);
            jdbc.update("""
                    UPDATE seat_reservation SET hold_expires_at = GREATEST(hold_expires_at, now() + interval '5 minutes')
                    WHERE booking_id = ? AND state = 'HELD'
                    """, bookingId);
        } catch (DataIntegrityViolationException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_IDEMPOTENCY_CONFLICT", "Payment idempotency key conflicts with an existing operation.");
        }
        return view(paymentId, userId);
    }

    @Transactional(readOnly = true)
    public PaymentView getOwned(String username, UUID paymentId) {
        return view(paymentId, userId(username));
    }

    PaymentView view(UUID paymentId, UUID userId) {
        List<PaymentView> rows = jdbc.query("""
                SELECT p.id, p.booking_id, p.provider_reference, p.amount, p.currency, p.status, p.created_at, p.updated_at
                FROM payment p JOIN booking b ON b.id = p.booking_id
                WHERE p.id = ? AND b.user_id = ?
                """, (rs, rowNum) -> new PaymentView(rs.getObject("id", UUID.class), rs.getObject("booking_id", UUID.class),
                rs.getString("provider_reference"), rs.getBigDecimal("amount"), rs.getString("currency"),
                rs.getString("status"), rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant()),
                paymentId, userId);
        if (rows.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment was not found.");
        return rows.getFirst();
    }

    UUID ownerId(String username, UUID paymentId) {
        List<UUID> rows = jdbc.query("""
                SELECT b.user_id FROM payment p JOIN booking b ON b.id = p.booking_id WHERE p.id = ?
                """, (rs, rowNum) -> rs.getObject(1, UUID.class), paymentId);
        if (rows.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment was not found.");
        UUID userId = userId(username);
        if (!rows.getFirst().equals(userId)) throw new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment was not found.");
        return userId;
    }

    private UUID userId(String username) {
        List<UUID> rows = jdbc.query("SELECT id FROM user_account WHERE email = ? AND active = TRUE",
                (rs, rowNum) -> rs.getObject("id", UUID.class), username);
        if (rows.isEmpty()) throw new ApiException(HttpStatus.UNAUTHORIZED, "UNKNOWN_USER", "Authenticated account was not found.");
        return rows.getFirst();
    }

    private String fingerprint(UUID bookingId, SimulatedPaymentOutcome outcome) {
        String value = bookingId + "|" + outcome;
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private record ExistingPayment(UUID paymentId, UUID bookingId, String fingerprint) { }
}
