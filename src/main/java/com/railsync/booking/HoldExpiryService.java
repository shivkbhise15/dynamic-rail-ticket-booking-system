package com.railsync.booking;

import com.railsync.events.OutboxWriter;
import com.railsync.inventory.AvailabilitySignal;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HoldExpiryService {
    private final JdbcTemplate jdbc;
    private final OutboxWriter outbox;
    private final ApplicationEventPublisher eventPublisher;

    public HoldExpiryService(JdbcTemplate jdbc, OutboxWriter outbox, ApplicationEventPublisher eventPublisher) {
        this.jdbc = jdbc;
        this.outbox = outbox;
        this.eventPublisher = eventPublisher;
    }

    @Scheduled(fixedDelayString = "${railsync.booking.expiry-sweep-interval}")
    @Transactional
    public void sweepExpiredHolds() {
        expireDueHolds();
    }

    @Transactional
    public void expireDueHolds() {
        var expired = jdbc.query("""
                UPDATE booking SET status = 'EXPIRED', updated_at = now()
                WHERE status IN ('HELD', 'PENDING_PAYMENT') AND hold_expires_at <= now()
                RETURNING id, train_id, journey_date, origin_stop_order, destination_stop_order
                """, (rs, rowNum) -> new ExpiredBooking(rs.getObject("id", java.util.UUID.class),
                rs.getObject("train_id", java.util.UUID.class), rs.getDate("journey_date").toLocalDate(),
                rs.getInt("origin_stop_order"), rs.getInt("destination_stop_order")));
        jdbc.update("""
                UPDATE seat_reservation SET state = 'EXPIRED'
                WHERE state = 'HELD' AND hold_expires_at <= now()
                """);
        for (ExpiredBooking booking : expired) {
            outbox.enqueue("Booking", booking.id(), "BookingExpired", java.util.Map.of("bookingId", booking.id()));
            eventPublisher.publishEvent(new AvailabilitySignal(booking.trainId(), booking.date(), booking.from(), booking.to()));
        }
    }

    private record ExpiredBooking(java.util.UUID id, java.util.UUID trainId, java.time.LocalDate date, int from, int to) { }
}
