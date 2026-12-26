package com.railsync.payment;

import com.railsync.api.ApiException;
import com.railsync.events.OutboxWriter;
import com.railsync.inventory.AvailabilitySignal;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class PaymentCallbackService {
    private final JdbcTemplate jdbc;
    private final PaymentService payments;
    private final OutboxWriter outbox;
    private final ApplicationEventPublisher eventPublisher;

    public PaymentCallbackService(JdbcTemplate jdbc, PaymentService payments, OutboxWriter outbox,
                                  ApplicationEventPublisher eventPublisher) {
        this.jdbc = jdbc;
        this.payments = payments;
        this.outbox = outbox;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public PaymentView accept(String username, UUID paymentId, PaymentCallbackRequest request) {
        if (request.callbackKey().trim().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_CALLBACK_KEY", "Callback key cannot be blank.");
        }
        UUID userId = payments.ownerId(username, paymentId);
        List<UUID> locked = jdbc.query("SELECT id FROM payment WHERE id = ? FOR UPDATE",
                (rs, rowNum) -> rs.getObject("id", UUID.class), paymentId);
        if (locked.isEmpty()) throw new ApiException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "Payment was not found.");

        jdbc.update("""
                INSERT INTO payment_callback_event (callback_key, payment_id, callback_status)
                VALUES (?, ?, ?) ON CONFLICT (callback_key) DO NOTHING
                """, request.callbackKey().trim(), paymentId, request.status().name());
        List<CallbackEvent> events = jdbc.query("""
                SELECT payment_id, callback_status FROM payment_callback_event WHERE callback_key = ?
                """, (rs, rowNum) -> new CallbackEvent(rs.getObject("payment_id", UUID.class),
                rs.getString("callback_status")), request.callbackKey().trim());
        CallbackEvent event = events.getFirst();
        if (!event.paymentId().equals(paymentId) || !event.status().equals(request.status().name())) {
            throw new ApiException(HttpStatus.CONFLICT, "CALLBACK_KEY_REUSED", "Callback key was already used for a different callback.");
        }

        List<String> current = jdbc.query("SELECT status FROM payment WHERE id = ?",
                (rs, rowNum) -> rs.getString("status"), paymentId);
        String status = current.getFirst();
        if (status.equals("PENDING")) {
            jdbc.update("UPDATE payment SET status = ?, updated_at = now() WHERE id = ? AND status = 'PENDING'",
                    request.status().name(), paymentId);
            UUID bookingId = jdbc.queryForObject("SELECT booking_id FROM payment WHERE id = ?", UUID.class, paymentId);
            String eventType = request.status() == PaymentCallbackStatus.SUCCEEDED ? "PaymentCompleted" : "PaymentFailed";
            outbox.enqueue("Payment", paymentId, eventType, java.util.Map.of(
                    "paymentId", paymentId, "bookingId", bookingId, "status", request.status().name()));
            if (request.status() != PaymentCallbackStatus.SUCCEEDED) {
                jdbc.update("UPDATE booking SET status = 'PAYMENT_FAILED', updated_at = now() WHERE id = ? AND status = 'PENDING_PAYMENT'", bookingId);
                jdbc.update("UPDATE seat_reservation SET state = 'RELEASED' WHERE booking_id = ? AND state = 'HELD'", bookingId);
                publishAvailability(bookingId);
            }
        } else if (!status.equals(request.status().name())) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_FINAL", "Payment already has a different final status.");
        }
        return payments.view(paymentId, userId);
    }

    private void publishAvailability(UUID bookingId) {
        List<BookingRoute> routes = jdbc.query("""
                SELECT train_id, journey_date, origin_stop_order, destination_stop_order FROM booking WHERE id = ?
                """, (rs, rowNum) -> new BookingRoute(rs.getObject("train_id", UUID.class),
                rs.getDate("journey_date").toLocalDate(), rs.getInt("origin_stop_order"),
                rs.getInt("destination_stop_order")), bookingId);
        if (!routes.isEmpty()) {
            BookingRoute route = routes.getFirst();
            eventPublisher.publishEvent(new AvailabilitySignal(route.trainId(), route.date(), route.from(), route.to()));
        }
    }

    private record CallbackEvent(UUID paymentId, String status) { }
    private record BookingRoute(UUID trainId, java.time.LocalDate date, int from, int to) { }
}
