package com.paymentsystem.model.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

/**
 * Records every inbound webhook we receive from the (mock) payment gateway,
 * keyed by the gateway's own event ID. Gateways like Stripe/Razorpay will
 * retry webhook delivery if they don't get a fast 200 OK, so this table is
 * how we make webhook processing idempotent too - if we've already seen
 * gatewayEventId, we acknowledge with 200 immediately and skip reprocessing.
 */
@Entity
@Table(name = "webhook_events", indexes = {
        @Index(name = "idx_webhook_gateway_event_id", columnList = "gatewayEventId", unique = true)
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WebhookEvent {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, unique = true)
    private String gatewayEventId;

    @Column(nullable = false)
    private String eventType;

    @Column(nullable = false)
    private UUID transactionId;

    @Lob
    private String rawPayload;

    @Column(nullable = false)
    private boolean processed;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant receivedAt;

    private Instant processedAt;
}
