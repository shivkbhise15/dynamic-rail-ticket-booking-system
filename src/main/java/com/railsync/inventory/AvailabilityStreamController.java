package com.railsync.inventory;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/trains/{trainId}/availability")
public class AvailabilityStreamController {
    private final AvailabilityHub hub;

    public AvailabilityStreamController(AvailabilityHub hub) { this.hub = hub; }

    @GetMapping(path = "/stream", produces = "text/event-stream")
    SseEmitter stream(@PathVariable UUID trainId,
                      @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                      @RequestParam int fromStopOrder,
                      @RequestParam int toStopOrder) {
        return hub.subscribe(trainId, new AvailabilitySignal(trainId, date, fromStopOrder, toStopOrder));
    }
}
