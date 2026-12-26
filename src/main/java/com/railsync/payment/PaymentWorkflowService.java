package com.railsync.payment;

import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class PaymentWorkflowService {
    private final PaymentService payments;
    private final PaymentCallbackService callbacks;
    private final BookingConfirmationService confirmations;

    public PaymentWorkflowService(PaymentService payments, PaymentCallbackService callbacks,
                                  BookingConfirmationService confirmations) {
        this.payments = payments;
        this.callbacks = callbacks;
        this.confirmations = confirmations;
    }

    public PaymentView initiate(String username, UUID bookingId, String key, CreatePaymentRequest request) {
        PaymentView payment = payments.initiate(username, bookingId, key, request.outcome());
        if (request.outcome() != SimulatedPaymentOutcome.PENDING) {
            PaymentCallbackStatus status = switch (request.outcome()) {
                case SUCCESS -> PaymentCallbackStatus.SUCCEEDED;
                case FAILURE -> PaymentCallbackStatus.FAILED;
                case TIMEOUT -> PaymentCallbackStatus.TIMED_OUT;
                case PENDING -> throw new IllegalStateException("Pending payment has no callback");
            };
            PaymentCallbackRequest callback = new PaymentCallbackRequest("sim-" + payment.paymentId() + "-" + status,
                    status);
            callbacks.accept(username, payment.paymentId(), callback);
            if (status == PaymentCallbackStatus.SUCCEEDED) confirmations.confirm(payment.paymentId());
        }
        return payments.getOwned(username, payment.paymentId());
    }

    public PaymentView callback(String username, UUID paymentId, PaymentCallbackRequest request) {
        PaymentView payment = callbacks.accept(username, paymentId, request);
        if (request.status() == PaymentCallbackStatus.SUCCEEDED) confirmations.confirm(paymentId);
        return payments.getOwned(username, payment.paymentId());
    }
}
