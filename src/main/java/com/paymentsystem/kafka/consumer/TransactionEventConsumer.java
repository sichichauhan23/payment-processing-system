package com.paymentsystem.kafka.consumer;

import com.paymentsystem.kafka.TransactionEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/**
 * Stands in for a downstream service - e.g. sending the user a push
 * notification / email receipt when a payment succeeds or fails. Kept
 * deliberately simple so the demo focuses on the event-driven wiring
 * (producer -> topic -> consumer group) rather than notification content.
 *
 * containerFactory + concurrency for this listener is configured in
 * KafkaConfig - in a real system you'd scale consumer instances/partitions
 * so a slow notification provider can't back up the whole topic.
 */
@Component
@Slf4j
public class TransactionEventConsumer {

    @KafkaListener(
            topics = "transaction-events",
            groupId = "notification-service",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void onTransactionEvent(TransactionEvent event) {
        log.info("[notification-service] Transaction {} for user {} is now {} (amount={} {})",
                event.getTransactionId(), event.getUserId(), event.getStatus(),
                event.getAmount(), event.getCurrency());

        switch (event.getStatus()) {
            case SUCCESS -> log.info("-> would send 'payment successful' receipt to user {}", event.getUserId());
            case FAILED -> log.info("-> would send 'payment failed' alert to user {}", event.getUserId());
            default -> log.debug("-> no notification needed for status {}", event.getStatus());
        }
    }
}
