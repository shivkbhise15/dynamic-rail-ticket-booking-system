package com.railsync.timetable;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/trains")
public class TrainSearchController {
    private final TrainSearchService service;

    public TrainSearchController(TrainSearchService service) {
        this.service = service;
    }

    @GetMapping
    List<TrainSearchResult> search(@RequestParam String origin,
                                   @RequestParam String destination,
                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.search(origin, destination, date);
    }

    @GetMapping("/{trainId}/route")
    List<RouteStop> route(@PathVariable UUID trainId) {
        return service.route(trainId);
    }
}
