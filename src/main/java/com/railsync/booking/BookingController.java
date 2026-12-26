package com.railsync.booking;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;
import java.util.UUID;

@RestController
@Validated
@RequestMapping("/api/v1/bookings")
public class BookingController {
    private final BookingHoldService service;

    public BookingController(BookingHoldService service) {
        this.service = service;
    }

    @PostMapping("/holds")
    @ResponseStatus(HttpStatus.CREATED)
    BookingView createHold(Principal principal,
                           @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 128) String idempotencyKey,
                           @Valid @RequestBody CreateHoldRequest request) {
        return service.createHold(principal.getName(), idempotencyKey, request);
    }

    @GetMapping("/{bookingId}")
    BookingView get(Principal principal, @PathVariable UUID bookingId) {
        return service.get(principal.getName(), bookingId);
    }

    @GetMapping
    java.util.List<BookingView> list(Principal principal) {
        return service.list(principal.getName());
    }

    @DeleteMapping("/{bookingId}/hold")
    BookingView release(Principal principal, @PathVariable UUID bookingId) {
        return service.release(principal.getName(), bookingId);
    }
}
