package com.paymentsystem.kafka;

import com.paymentsystem.model.enums.TransactionStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Event published to Kafka every time a transaction changes state.
 * Downstream consumers (notification service, fraud checks, analytics -
 * only the notification consumer is implemented here, the rest are the
 * kind of thing you'd point at in an interview as "this is where a fraud
 * service would plug in") react to these instead of coupling directly to
 * PaymentService.
 */
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransactionEvent {
    private UUID transactionId;
    private String userId;
    private TransactionStatus status;
    private BigDecimal amount;
    private String currency;
    private String gatewayReference;
    private Instant eventTime;
}
