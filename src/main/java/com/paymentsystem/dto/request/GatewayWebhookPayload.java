package com.paymentsystem.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Mimics the shape of a real gateway webhook (Stripe/Razorpay style):
 * a unique event id (for dedup), an event type, and the reference that
 * ties it back to our own Transaction.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GatewayWebhookPayload {

    @NotBlank
    private String eventId;

    @NotBlank
    private String eventType; // e.g. payment.succeeded, payment.failed

    @NotBlank
    private String gatewayReference;

    private String transactionId;
}
