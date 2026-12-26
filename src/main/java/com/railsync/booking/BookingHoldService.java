package com.railsync.booking;

import com.railsync.api.ApiException;
import com.railsync.events.OutboxWriter;
import com.railsync.inventory.AvailabilitySignal;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
public class BookingHoldService {
    private final JdbcTemplate jdbc;
    private final HoldExpiryService expiryService;
    private final OutboxWriter outbox;
    private final ApplicationEventPublisher eventPublisher;
    private final Duration holdDuration;

    public BookingHoldService(JdbcTemplate jdbc, HoldExpiryService expiryService, OutboxWriter outbox,
                              ApplicationEventPublisher eventPublisher,
                              @Value("${railsync.booking.hold-duration}") Duration holdDuration) {
        this.jdbc = jdbc;
        this.expiryService = expiryService;
        this.outbox = outbox;
        this.eventPublisher = eventPublisher;
        this.holdDuration = holdDuration;
    }

    @Transactional
    public BookingView createHold(String username, String idempotencyKey, CreateHoldRequest request) {
        validateRequest(idempotencyKey, request);
        UUID userId = findUserId(username);
        String fingerprint = fingerprint(request);
        BookingView prior = existingIdempotent(userId, idempotencyKey, fingerprint);
        if (prior != null) return prior;

        validateJourney(request);
        expiryService.expireDueHolds();
        List<UUID> seats = request.passengers().stream().map(HoldPassengerRequest::seatId).sorted().toList();
        for (UUID seatId : seats) lockAndValidateSeat(seatId, request.trainId());

        // Re-check after acquiring seat locks so concurrent retries with the same key are idempotent.
        prior = existingIdempotent(userId, idempotencyKey, fingerprint);
        if (prior != null) return prior;

        for (UUID seatId : seats) {
            Boolean occupied = jdbc.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1 FROM seat_reservation r
                        WHERE r.seat_id = ? AND r.journey_date = ?
                          AND r.from_stop_order < ? AND r.to_stop_order > ?
                          AND (r.state = 'CONFIRMED' OR (r.state = 'HELD' AND r.hold_expires_at > now()))
                    )
                    """, Boolean.class, seatId, request.journeyDate(), request.toStopOrder(), request.fromStopOrder());
            if (Boolean.TRUE.equals(occupied)) {
                throw new ApiException(HttpStatus.CONFLICT, "SEAT_UNAVAILABLE", "One or more selected seats are held or booked for an overlapping journey segment.");
            }
        }

        UUID bookingId = UUID.randomUUID();
        Instant expiresAt = Instant.now().plus(holdDuration);
        try {
            jdbc.update("""
                    INSERT INTO booking (id, user_id, train_id, journey_date, origin_stop_order,
                                         destination_stop_order, status, idempotency_key,
                                         request_fingerprint, hold_expires_at)
                    VALUES (?, ?, ?, ?, ?, ?, 'HELD', ?, ?, ?)
                    """, bookingId, userId, request.trainId(), request.journeyDate(),
                    request.fromStopOrder(), request.toStopOrder(), idempotencyKey.trim(), fingerprint,
                    Timestamp.from(expiresAt));

            for (HoldPassengerRequest passenger : request.passengers()) {
                jdbc.update("""
                        INSERT INTO booking_passenger (id, booking_id, passenger_name, seat_id)
                        VALUES (?, ?, ?, ?)
                        """, UUID.randomUUID(), bookingId, passenger.fullName().trim(), passenger.seatId());
                jdbc.update("""
                        INSERT INTO seat_reservation (id, seat_id, booking_id, journey_date,
                                                      from_stop_order, to_stop_order, state, hold_expires_at)
                        VALUES (?, ?, ?, ?, ?, ?, 'HELD', ?)
                        """, UUID.randomUUID(), passenger.seatId(), bookingId, request.journeyDate(),
                        request.fromStopOrder(), request.toStopOrder(), Timestamp.from(expiresAt));
            }
            outbox.enqueue("Booking", bookingId, "SeatHeld", java.util.Map.of(
                    "trainId", request.trainId(), "journeyDate", request.journeyDate(),
                    "fromStopOrder", request.fromStopOrder(), "toStopOrder", request.toStopOrder(),
                    "seatIds", seats, "holdExpiresAt", expiresAt));
            eventPublisher.publishEvent(new AvailabilitySignal(request.trainId(), request.journeyDate(),
                    request.fromStopOrder(), request.toStopOrder()));
        } catch (DataIntegrityViolationException exception) {
            throw new ApiException(HttpStatus.CONFLICT, "SEAT_UNAVAILABLE", "The hold conflicted with another request or an idempotency key already used with different details.");
        }
        return getForUser(bookingId, userId);
    }

    @Transactional(readOnly = true)
    public BookingView get(String username, UUID bookingId) {
        return getForUser(bookingId, findUserId(username));
    }

    @Transactional(readOnly = true)
    public List<BookingView> list(String username) {
        UUID userId = findUserId(username);
        List<UUID> ids = jdbc.query("SELECT id FROM booking WHERE user_id = ? ORDER BY created_at DESC LIMIT 100",
                (rs, rowNum) -> rs.getObject("id", UUID.class), userId);
        return ids.stream().map(id -> getForUser(id, userId)).toList();
    }

    @Transactional
    public BookingView release(String username, UUID bookingId) {
        UUID userId = findUserId(username);
        expiryService.expireDueHolds();
        Integer locked = jdbc.query("SELECT id FROM booking WHERE id = ? AND user_id = ? FOR UPDATE",
                rs -> rs.next() ? 1 : null, bookingId, userId);
        if (locked == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "BOOKING_NOT_FOUND", "Booking was not found.");
        }
        jdbc.update("UPDATE booking SET status = 'RELEASED', updated_at = now() WHERE id = ? AND status = 'HELD'", bookingId);
        jdbc.update("UPDATE seat_reservation SET state = 'RELEASED' WHERE booking_id = ? AND state = 'HELD'", bookingId);
        BookingRoute route = jdbc.queryForObject("""
                SELECT train_id, journey_date, origin_stop_order, destination_stop_order FROM booking WHERE id = ?
                """, (rs, rowNum) -> new BookingRoute(rs.getObject("train_id", UUID.class),
                rs.getDate("journey_date").toLocalDate(), rs.getInt("origin_stop_order"),
                rs.getInt("destination_stop_order")), bookingId);
        outbox.enqueue("Booking", bookingId, "BookingReleased", java.util.Map.of("bookingId", bookingId));
        eventPublisher.publishEvent(new AvailabilitySignal(route.trainId(), route.date(), route.from(), route.to()));
        return getForUser(bookingId, userId);
    }

    private void validateRequest(String key, CreateHoldRequest request) {
        if (key == null || key.isBlank() || key.trim().length() > 128) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IDEMPOTENCY_KEY", "Idempotency-Key must contain 1 to 128 characters.");
        }
        if (request.journeyDate().isBefore(LocalDate.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE", "Journey date must be today or a future date.");
        }
        if (request.fromStopOrder() < 0 || request.toStopOrder() <= request.fromStopOrder()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SEGMENT", "Journey segment must have a non-negative origin before its destination.");
        }
        if (holdDuration.isNegative() || holdDuration.isZero()) {
            throw new IllegalStateException("railsync.booking.hold-duration must be positive");
        }
        List<UUID> seatIds = request.passengers().stream().map(HoldPassengerRequest::seatId).toList();
        if (seatIds.stream().distinct().count() != seatIds.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "DUPLICATE_SEAT", "Each passenger must have a different physical seat.");
        }
    }

    private void validateJourney(CreateHoldRequest request) {
        Boolean valid = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM train t
                    JOIN train_stop a ON a.train_id = t.id AND a.stop_order = ?
                    JOIN train_stop b ON b.train_id = t.id AND b.stop_order = ?
                    WHERE t.id = ? AND t.active = TRUE
                )
                """, Boolean.class, request.fromStopOrder(), request.toStopOrder(), request.trainId());
        if (!Boolean.TRUE.equals(valid)) {
            Boolean trainExists = jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM train WHERE id = ? AND active = TRUE)", Boolean.class, request.trainId());
            if (!Boolean.TRUE.equals(trainExists)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "TRAIN_NOT_FOUND", "Train was not found.");
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SEGMENT", "Both stop orders must exist on this train and follow its route.");
        }
    }

    private void lockAndValidateSeat(UUID seatId, UUID trainId) {
        List<UUID> result = jdbc.query("""
                SELECT s.id FROM seat s JOIN coach c ON c.id = s.coach_id
                WHERE s.id = ? AND c.train_id = ? FOR UPDATE OF s
                """, (rs, rowNum) -> rs.getObject(1, UUID.class), seatId, trainId);
        if (result.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SEAT", "A selected seat does not belong to the requested train.");
        }
    }

    private BookingView existingIdempotent(UUID userId, String key, String fingerprint) {
        List<ExistingBooking> existing = jdbc.query("""
                SELECT id, request_fingerprint FROM booking WHERE user_id = ? AND idempotency_key = ?
                """, (rs, rowNum) -> new ExistingBooking(rs.getObject("id", UUID.class), rs.getString("request_fingerprint")),
                userId, key.trim());
        if (existing.isEmpty()) return null;
        ExistingBooking booking = existing.getFirst();
        if (!booking.fingerprint().trim().equals(fingerprint)) {
            throw new ApiException(HttpStatus.CONFLICT, "IDEMPOTENCY_KEY_REUSED", "This Idempotency-Key was already used for a different hold request.");
        }
        return getForUser(booking.id(), userId);
    }

    private UUID findUserId(String username) {
        List<UUID> ids = jdbc.query("SELECT id FROM user_account WHERE email = ? AND active = TRUE",
                (rs, rowNum) -> rs.getObject("id", UUID.class), username);
        if (ids.isEmpty()) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNKNOWN_USER", "Authenticated account was not found.");
        }
        return ids.getFirst();
    }

    private BookingView getForUser(UUID bookingId, UUID userId) {
        List<BookingView> views = jdbc.query("""
                SELECT b.id, b.status, b.journey_date, b.origin_stop_order, b.destination_stop_order,
                       b.hold_expires_at, r.seat_id, s.seat_number, bp.passenger_name, r.state AS reservation_state
                FROM booking b
                LEFT JOIN seat_reservation r ON r.booking_id = b.id
                LEFT JOIN seat s ON s.id = r.seat_id
                LEFT JOIN booking_passenger bp ON bp.booking_id = b.id AND bp.seat_id = r.seat_id
                WHERE b.id = ? AND b.user_id = ?
                ORDER BY s.seat_number
                """, rs -> {
            if (!rs.next()) return List.of();
            UUID id = rs.getObject("id", UUID.class);
            String status = rs.getString("status");
            LocalDate date = rs.getDate("journey_date").toLocalDate();
            int from = rs.getInt("origin_stop_order");
            int to = rs.getInt("destination_stop_order");
            Timestamp expiration = rs.getTimestamp("hold_expires_at");
            Instant expiresAt = expiration == null ? null : expiration.toInstant();
            List<HeldSeatView> seats = new ArrayList<>();
            do {
                UUID seatId = (UUID) rs.getObject("seat_id");
                if (seatId != null) seats.add(new HeldSeatView(seatId, rs.getString("seat_number"),
                        rs.getString("passenger_name"), rs.getString("reservation_state")));
            } while (rs.next());
            return List.of(new BookingView(id, status, date, from, to, expiresAt, seats));
        }, bookingId, userId);
        if (views.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "BOOKING_NOT_FOUND", "Booking was not found.");
        }
        return views.getFirst();
    }

    private String fingerprint(CreateHoldRequest request) {
        String seats = request.passengers().stream()
                .sorted(Comparator.comparing(passenger -> passenger.seatId().toString()))
                .map(passenger -> passenger.seatId() + ":" + passenger.fullName().trim())
                .reduce((left, right) -> left + "|" + right).orElse("");
        String canonical = request.trainId() + "|" + request.journeyDate() + "|" + request.fromStopOrder()
                + "|" + request.toStopOrder() + "|" + seats;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private record ExistingBooking(UUID id, String fingerprint) { }
    private record BookingRoute(UUID trainId, LocalDate date, int from, int to) { }
}
