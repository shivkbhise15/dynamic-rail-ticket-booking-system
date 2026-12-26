package com.railsync.timetable;

import com.railsync.api.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Time;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

@Service
public class TrainSearchService {
    private final JdbcTemplate jdbc;

    public TrainSearchService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<TrainSearchResult> search(String origin, String destination, LocalDate date) {
        String from = normalizeCode(origin, "origin");
        String to = normalizeCode(destination, "destination");
        if (from.equals(to)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_JOURNEY", "Origin and destination must be different stations.");
        }
        if (date == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_DATE", "Journey date is required.");
        }

        String sql = """
                SELECT t.id, t.train_number, t.name AS train_name,
                       fs.stop_order AS origin_order, ds.stop_order AS destination_order,
                       os.code AS origin_code, os.name AS origin_name,
                       dst.code AS destination_code, dst.name AS destination_name,
                       fs.departure_time, fs.day_offset AS origin_day,
                       ds.arrival_time, ds.day_offset AS destination_day,
                       string_agg(DISTINCT c.travel_class, ',' ORDER BY c.travel_class) AS travel_classes
                FROM train t
                JOIN train_stop fs ON fs.train_id = t.id
                JOIN station os ON os.id = fs.station_id AND os.active = TRUE
                JOIN train_stop ds ON ds.train_id = t.id AND ds.stop_order > fs.stop_order
                JOIN station dst ON dst.id = ds.station_id AND dst.active = TRUE
                LEFT JOIN coach c ON c.train_id = t.id
                WHERE t.active = TRUE AND upper(os.code) = ? AND upper(dst.code) = ?
                GROUP BY t.id, t.train_number, t.name, fs.stop_order, ds.stop_order,
                         os.code, os.name, dst.code, dst.name, fs.departure_time,
                         fs.day_offset, ds.arrival_time, ds.day_offset
                ORDER BY fs.departure_time, t.train_number
                """;

        return jdbc.query(sql, (rs, rowNum) -> {
            int originDay = rs.getInt("origin_day");
            int destinationDay = rs.getInt("destination_day");
            var departure = rs.getTime("departure_time").toLocalTime();
            var arrival = rs.getTime("arrival_time").toLocalTime();
            LocalDate base = LocalDate.of(2000, 1, 1);
            int duration = (int) Duration.between(
                    LocalDateTime.of(base.plusDays(originDay), departure),
                    LocalDateTime.of(base.plusDays(destinationDay), arrival)).toMinutes();
            String classes = rs.getString("travel_classes");
            List<String> travelClasses = classes == null ? List.of() : Arrays.asList(classes.split(","));
            return new TrainSearchResult(rs.getObject("id", UUID.class), rs.getString("train_number"),
                    rs.getString("train_name"), date, rs.getString("origin_code"), rs.getString("origin_name"),
                    rs.getString("destination_code"), rs.getString("destination_name"), rs.getInt("origin_order"),
                    rs.getInt("destination_order"), departure, arrival, duration, travelClasses);
        }, from, to);
    }

    public List<RouteStop> route(UUID trainId) {
        if (!trainExists(trainId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "TRAIN_NOT_FOUND", "Train was not found.");
        }
        return jdbc.query("""
                SELECT ts.stop_order, s.code, s.name, ts.arrival_time, ts.departure_time, ts.day_offset
                FROM train_stop ts JOIN station s ON s.id = ts.station_id
                WHERE ts.train_id = ? ORDER BY ts.stop_order
                """, (rs, rowNum) -> new RouteStop(rs.getInt("stop_order"), rs.getString("code"),
                rs.getString("name"), time(rs.getTime("arrival_time")), time(rs.getTime("departure_time")),
                rs.getInt("day_offset")), trainId);
    }

    private boolean trainExists(UUID trainId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM train WHERE id = ? AND active = TRUE)", Boolean.class, trainId));
    }

    private String normalizeCode(String value, String field) {
        if (value == null || !value.trim().matches("[A-Za-z0-9]{2,10}")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATION_CODE", field + " must be a station code (2 to 10 letters or digits). ");
        }
        return value.trim().toUpperCase();
    }

    private java.time.LocalTime time(Time value) {
        return value == null ? null : value.toLocalTime();
    }
}
