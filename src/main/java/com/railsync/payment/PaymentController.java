package com.railsync.payment;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.validation.annotation.Validated;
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
@RequestMapping("/api/v1")
public class PaymentController {
    private final PaymentWorkflowService workflow;
    private final PaymentService payments;

    public PaymentController(PaymentWorkflowService workflow, PaymentService payments) {
        this.workflow = workflow;
        this.payments = payments;
    }

    @PostMapping("/bookings/{bookingId}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    PaymentView initiate(Principal principal, @PathVariable UUID bookingId,
                         @RequestHeader("Idempotency-Key") @NotBlank @Size(max = 128) String key,
                         @Valid @RequestBody CreatePaymentRequest request) {
        return workflow.initiate(principal.getName(), bookingId, key, request);
    }

    @PostMapping("/payments/{paymentId}/callbacks")
    PaymentView callback(Principal principal, @PathVariable UUID paymentId,
                         @Valid @RequestBody PaymentCallbackRequest request) {
        return workflow.callback(principal.getName(), paymentId, request);
    }

    @GetMapping("/payments/{paymentId}")
    PaymentView get(Principal principal, @PathVariable UUID paymentId) {
        return payments.getOwned(principal.getName(), paymentId);
    }
}
