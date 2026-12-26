package com.railsync.inventory;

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
@RequestMapping("/api/v1/trains/{trainId}/coaches")
public class SeatAvailabilityController {
    private final SeatAvailabilityService service;

    public SeatAvailabilityController(SeatAvailabilityService service) {
        this.service = service;
    }

    @GetMapping
    List<CoachLayout> layouts(@PathVariable UUID trainId,
                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                              @RequestParam int fromStopOrder,
                              @RequestParam int toStopOrder,
                              @RequestParam(required = false) String travelClass) {
        return service.layouts(trainId, date, fromStopOrder, toStopOrder, travelClass);
    }
}
