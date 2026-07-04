package com.paymentsystem.service;

import com.paymentsystem.client.MockPaymentGatewayClient;
import com.paymentsystem.dto.request.PaymentRequest;
import com.paymentsystem.dto.response.TransactionResponse;
import com.paymentsystem.kafka.TransactionEvent;
import com.paymentsystem.kafka.producer.TransactionEventProducer;
import com.paymentsystem.model.entity.Transaction;
import com.paymentsystem.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Instant;

/**
 * Orchestrates a single payment request end to end:
 *
 *   1. Idempotency check (Redis fast-path + DB unique constraint backstop)
 *   2. Create a PENDING Transaction row
 *   3. Call the (mock) gateway, protected by circuit breaker/retry/rate limiter
 *   4. On success: write ledger CREDIT entry + mark transaction SUCCESS atomically
 *      On failure: mark transaction FAILED, no ledger entry is written
 *   5. Publish a TransactionEvent to Kafka either way
 *
 * All actual DB writes are delegated to PaymentTransactionWriter (a separate
 * bean) rather than done here directly - see that class for why: calling
 * @Transactional methods on `this` from inside the same class silently skips
 * Spring's transaction proxy, a classic, easy-to-miss bug.
 *
 * The idempotency guarantee this gives you: if a client's HTTP request
 * times out and they retry with the SAME idempotencyKey, they always get
 * back the result of the FIRST attempt - we never charge/credit twice for
 * one logical request.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class PaymentService {

    private final TransactionRepository transactionRepository;
    private final IdempotencyService idempotencyService;
    private final PaymentTransactionWriter transactionWriter;
    private final MockPaymentGatewayClient gatewayClient;
    private final TransactionEventProducer eventProducer;

    public TransactionResponse processPayment(String idempotencyKey, PaymentRequest request) {
        // --- Fast path: Redis lock ---
        boolean firstAttempt = idempotencyService.tryAcquire(idempotencyKey);

        if (!firstAttempt) {
            // Someone already claimed this key. It's either mid-flight or
            // already finished - either way, the DB row is the truth.
            return transactionRepository.findByIdempotencyKey(idempotencyKey)
                    .map(tx -> TransactionResponse.from(tx, true))
                    .orElseThrow(() -> new IllegalStateException(
                            "Idempotency key locked but no transaction found yet - retry shortly"));
        }

        try {
            // --- Backstop: DB unique constraint ---
            // Covers the tiny race window where two requests both pass the
            // Redis check before either has written to Postgres.
            var existing = transactionRepository.findByIdempotencyKey(idempotencyKey);
            if (existing.isPresent()) {
                return TransactionResponse.from(existing.get(), true);
            }

            Transaction transaction = transactionWriter.createPendingTransaction(idempotencyKey, request);
            return executeCharge(transaction, request);
        } catch (Exception ex) {
            // Only release the Redis lock on failures BEFORE we persisted a
            // transaction row - once a row exists, the DB constraint is the
            // guard, and we want retries to find that row, not race a new one.
            idempotencyService.release(idempotencyKey);
            throw ex;
        }
    }

    private TransactionResponse executeCharge(Transaction transaction, PaymentRequest request) {
        transaction = transactionWriter.markProcessing(transaction);

        MockPaymentGatewayClient.GatewayChargeResult result =
                gatewayClient.charge(transaction.getId(), request.getAmount(), request.getCurrency());

        Transaction settled;
        if (result.success()) {
            settled = transactionWriter.settleSuccess(transaction, result.gatewayReference(), request);
        } else {
            settled = transactionWriter.markFailed(transaction, result.failureReason());
        }

        publishEvent(settled);
        idempotencyService.markComplete(settled.getIdempotencyKey());
        return TransactionResponse.from(settled, false);
    }

    private void publishEvent(Transaction transaction) {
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
}
