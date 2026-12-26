package com.railsync.inventory;

import com.railsync.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class SeatAvailabilityService {
    private static final List<String> CLASSES = List.of("SLEEPER", "AC_3", "AC_2", "AC_1", "CHAIR_CAR");
    private final JdbcTemplate jdbc;

    public SeatAvailabilityService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<CoachLayout> layouts(UUID trainId, LocalDate date, int fromOrder, int toOrder, String travelClass) {
        if (date == null || date.isBefore(LocalDate.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE", "Journey date must be today or a future date.");
        }
        if (fromOrder < 0 || toOrder <= fromOrder) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SEGMENT", "Journey segment must have a non-negative origin before its destination.");
        }
        validateSegment(trainId, fromOrder, toOrder);
        String normalizedClass = null;
        if (travelClass != null && !travelClass.isBlank()) {
            normalizedClass = travelClass.trim().toUpperCase(Locale.ROOT);
            if (!CLASSES.contains(normalizedClass)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_TRAVEL_CLASS", "Unsupported travel class.");
            }
        }

        String sql = """
                SELECT c.id AS coach_id, c.coach_code, c.travel_class, c.coach_order,
                       s.id AS seat_id, s.seat_number, s.berth_type, s.layout_row, s.layout_column,
                       CASE
                         WHEN sr.state = 'CONFIRMED' THEN 'BOOKED'
                         WHEN sr.state = 'HELD' THEN 'HELD'
                         ELSE 'AVAILABLE'
                       END AS seat_status
                FROM coach c
                JOIN seat s ON s.coach_id = c.id
                LEFT JOIN seat_reservation sr ON sr.seat_id = s.id
                     AND sr.journey_date = ?
                     AND sr.from_stop_order < ?
                     AND sr.to_stop_order > ?
                     AND (sr.state = 'CONFIRMED' OR (sr.state = 'HELD' AND sr.hold_expires_at > now()))
                WHERE c.train_id = ? AND (?::varchar IS NULL OR c.travel_class = ?)
                ORDER BY c.coach_order, s.layout_row, s.layout_column, s.seat_number
                """;
        List<Object> args = new ArrayList<>(List.of(date, toOrder, fromOrder, trainId));
        args.add(normalizedClass);
        args.add(normalizedClass);
        Map<UUID, CoachBuilder> coaches = new LinkedHashMap<>();
        jdbc.query(sql, rs -> {
            UUID coachId = rs.getObject("coach_id", UUID.class);
            CoachBuilder coach = coaches.computeIfAbsent(coachId, id -> new CoachBuilder(id,
                    rsString(rs, "coach_code"), rsString(rs, "travel_class"), rsInt(rs, "coach_order")));
            coach.seats.add(new SeatAvailability(rs.getObject("seat_id", UUID.class), rs.getString("seat_number"),
                    rs.getString("berth_type"), rs.getInt("layout_row"), rs.getInt("layout_column"),
                    SeatStatus.valueOf(rs.getString("seat_status"))));
        }, args.toArray());
        return coaches.values().stream().map(CoachBuilder::build).toList();
    }

    private void validateSegment(UUID trainId, int fromOrder, int toOrder) {
        Boolean exists = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM train_stop a JOIN train_stop b ON b.train_id = a.train_id
                    WHERE a.train_id = ? AND a.stop_order = ? AND b.stop_order = ?
                )
                """, Boolean.class, trainId, fromOrder, toOrder);
        if (!Boolean.TRUE.equals(exists)) {
            Boolean trainExists = jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM train WHERE id = ? AND active = TRUE)", Boolean.class, trainId);
            if (!Boolean.TRUE.equals(trainExists)) {
                throw new ApiException(HttpStatus.NOT_FOUND, "TRAIN_NOT_FOUND", "Train was not found.");
            }
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_SEGMENT", "Both stop orders must exist on this train and follow its route.");
        }
    }

    private String rsString(java.sql.ResultSet rs, String column) {
        try { return rs.getString(column); } catch (java.sql.SQLException e) { throw new IllegalStateException(e); }
    }

    private int rsInt(java.sql.ResultSet rs, String column) {
        try { return rs.getInt(column); } catch (java.sql.SQLException e) { throw new IllegalStateException(e); }
    }

    private static final class CoachBuilder {
        private final UUID id;
        private final String code;
        private final String travelClass;
        private final int order;
        private final List<SeatAvailability> seats = new ArrayList<>();

        private CoachBuilder(UUID id, String code, String travelClass, int order) {
            this.id = id;
            this.code = code;
            this.travelClass = travelClass;
            this.order = order;
        }

        private CoachLayout build() { return new CoachLayout(id, code, travelClass, order, List.copyOf(seats)); }
    }
}
