package com.paymentsystem.kafka.producer;

import com.paymentsystem.kafka.TransactionEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

/**
 * Publishes to the "transaction-events" topic.
 *
 * We key each message on transactionId. That matters: Kafka guarantees
 * ordering only within a partition, and messages with the same key always
 * land on the same partition. So all events for one transaction (PENDING ->
 * PROCESSING -> SUCCESS/FAILED) are guaranteed to be consumed in order,
 * even though the topic as a whole is partitioned for throughput.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class TransactionEventProducer {

    public static final String TOPIC = "transaction-events";

    private final KafkaTemplate<String, TransactionEvent> kafkaTemplate;

    public void publish(TransactionEvent event) {
        kafkaTemplate.send(TOPIC, event.getTransactionId().toString(), event)
                .whenComplete((result, ex) -> {
                    if (ex != null) {
                        log.error("Failed to publish transaction event {}: {}", event.getTransactionId(), ex.getMessage());
                    } else {
                        log.debug("Published event for transaction {} status={} to partition {}",
                                event.getTransactionId(), event.getStatus(),
                                result.getRecordMetadata().partition());
                    }
                });
    }
}
