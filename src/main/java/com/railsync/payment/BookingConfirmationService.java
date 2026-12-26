package com.railsync.payment;

import com.railsync.booking.HoldExpiryService;
import com.railsync.events.OutboxWriter;
import com.railsync.inventory.AvailabilitySignal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class BookingConfirmationService {
    private static final Logger log = LoggerFactory.getLogger(BookingConfirmationService.class);
    private final JdbcTemplate jdbc;
    private final HoldExpiryService expiryService;
    private final OutboxWriter outbox;
    private final ApplicationEventPublisher eventPublisher;

    public BookingConfirmationService(JdbcTemplate jdbc, HoldExpiryService expiryService, OutboxWriter outbox,
                                      ApplicationEventPublisher eventPublisher) {
        this.jdbc = jdbc;
        this.expiryService = expiryService;
        this.outbox = outbox;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public boolean confirm(UUID paymentId) {
        expiryService.expireDueHolds();
        List<PaymentBooking> rows = jdbc.query("""
                SELECT p.status AS payment_status, b.id AS booking_id, b.status AS booking_status
                FROM payment p JOIN booking b ON b.id = p.booking_id
                WHERE p.id = ? FOR UPDATE OF p, b
                """, (rs, rowNum) -> new PaymentBooking(rs.getString("payment_status"),
                rs.getObject("booking_id", UUID.class), rs.getString("booking_status")), paymentId);
        if (rows.isEmpty() || !rows.getFirst().paymentStatus().equals("SUCCEEDED")) return false;
        PaymentBooking row = rows.getFirst();
        if (row.bookingStatus().equals("CONFIRMED")) return true;
        if (!row.bookingStatus().equals("PENDING_PAYMENT")) return false;
        Integer expected = jdbc.queryForObject("SELECT count(*) FROM booking_passenger WHERE booking_id = ?", Integer.class, row.bookingId());
        Integer held = jdbc.queryForObject("SELECT count(*) FROM seat_reservation WHERE booking_id = ? AND state = 'HELD' AND hold_expires_at > now()", Integer.class, row.bookingId());
        if (expected == null || expected == 0 || !expected.equals(held)) return false;
        jdbc.update("UPDATE seat_reservation SET state = 'CONFIRMED', hold_expires_at = NULL WHERE booking_id = ? AND state = 'HELD'", row.bookingId());
        jdbc.update("UPDATE booking SET status = 'CONFIRMED', hold_expires_at = NULL, updated_at = now() WHERE id = ? AND status = 'PENDING_PAYMENT'", row.bookingId());
        BookingRoute route = jdbc.queryForObject("""
                SELECT train_id, journey_date, origin_stop_order, destination_stop_order FROM booking WHERE id = ?
                """, (rs, rowNum) -> new BookingRoute(rs.getObject("train_id", UUID.class),
                rs.getDate("journey_date").toLocalDate(), rs.getInt("origin_stop_order"),
                rs.getInt("destination_stop_order")), row.bookingId());
        outbox.enqueue("Booking", row.bookingId(), "BookingConfirmed", java.util.Map.of("bookingId", row.bookingId()));
        eventPublisher.publishEvent(new AvailabilitySignal(route.trainId(), route.date(), route.from(), route.to()));
        return true;
    }

    @Scheduled(fixedDelayString = "${railsync.booking.expiry-sweep-interval}")
    public void retrySuccessfulPayments() {
        List<UUID> paymentIds = jdbc.query("""
                SELECT p.id FROM payment p JOIN booking b ON b.id = p.booking_id
                WHERE p.status = 'SUCCEEDED' AND b.status = 'PENDING_PAYMENT'
                ORDER BY p.updated_at LIMIT 50
                """, (rs, rowNum) -> rs.getObject("id", UUID.class));
        for (UUID paymentId : paymentIds) {
            try { confirm(paymentId); } catch (RuntimeException exception) {
                log.warn("Payment {} is complete but booking confirmation will be retried", paymentId, exception);
            }
        }
    }

    private record PaymentBooking(String paymentStatus, UUID bookingId, String bookingStatus) { }
    private record BookingRoute(UUID trainId, java.time.LocalDate date, int from, int to) { }
}
