package com.paymentsystem.service;

import com.paymentsystem.dto.request.GatewayWebhookPayload;
import com.paymentsystem.kafka.TransactionEvent;
import com.paymentsystem.kafka.producer.TransactionEventProducer;
import com.paymentsystem.model.entity.Transaction;
import com.paymentsystem.model.entity.WebhookEvent;
import com.paymentsystem.model.enums.TransactionStatus;
import com.paymentsystem.repository.TransactionRepository;
import com.paymentsystem.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * Handles asynchronous status updates pushed BY the gateway (as opposed to
 * the synchronous charge() call we make TO the gateway in PaymentService).
 * Real gateways use this pattern because some payment methods (bank
 * transfers, UPI, 3DS challenges) don't resolve within a single HTTP
 * request/response cycle.
 *
 * Idempotency here works the same way as on the inbound API: gatewayEventId
 * is unique in the DB, so if the gateway retries delivery (which Stripe and
 * Razorpay both do aggressively until they get a 200), we detect the dup,
 * skip reprocessing, and still return 200 so they stop retrying.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class WebhookService {

    private final WebhookEventRepository webhookEventRepository;
    private final TransactionRepository transactionRepository;
    private final TransactionEventProducer eventProducer;

    @Transactional
    public void handleWebhook(GatewayWebhookPayload payload) {
        if (webhookEventRepository.existsByGatewayEventId(payload.getEventId())) {
            log.info("Duplicate webhook event {} received, ignoring (already processed)", payload.getEventId());
            return;
        }

        UUID transactionId = UUID.fromString(payload.getTransactionId());
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new IllegalArgumentException("No transaction found for id " + transactionId));

        WebhookEvent webhookEvent = WebhookEvent.builder()
                .gatewayEventId(payload.getEventId())
                .eventType(payload.getEventType())
                .transactionId(transactionId)
                .rawPayload(payload.toString())
                .processed(false)
                .build();

        applyStatusTransition(transaction, payload.getEventType());
        transactionRepository.save(transaction);

        webhookEvent.setProcessed(true);
        webhookEvent.setProcessedAt(Instant.now());
        webhookEventRepository.save(webhookEvent);

        eventProducer.publish(TransactionEvent.builder()
                .transactionId(transaction.getId())
                .userId(transaction.getUserId())
                .status(transaction.getStatus())
                .amount(transaction.getAmount())
                .currency(transaction.getCurrency())
                .gatewayReference(transaction.getGatewayReference())
                .eventTime(Instant.now())
                .build());
    }

    private void applyStatusTransition(Transaction transaction, String eventType) {
        switch (eventType) {
            case "payment.succeeded" -> transaction.setStatus(TransactionStatus.SUCCESS);
            case "payment.failed" -> transaction.setStatus(TransactionStatus.FAILED);
            case "payment.reversed" -> transaction.setStatus(TransactionStatus.REVERSED);
            default -> log.warn("Unhandled webhook event type: {}", eventType);
        }
    }
}
