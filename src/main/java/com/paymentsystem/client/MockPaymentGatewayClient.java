package com.paymentsystem.client;

import com.paymentsystem.exception.PaymentGatewayException;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Stands in for a real gateway (Stripe/Razorpay/etc). It randomly fails and
 * randomly slow-responds so the resilience wiring (circuit breaker, retry,
 * rate limiter) has something real to react to instead of an always-happy
 * mock that would prove nothing in a demo.
 *
 * Resilience4j annotations, in the order they apply:
 * 1. RateLimiter  - caps how many calls/sec we're willing to send outbound,
 *                    protecting the (fictional) gateway from being hammered.
 * 2. CircuitBreaker - if failures exceed the configured threshold in the
 *                    sliding window, the circuit trips OPEN and further
 *                    calls fail fast (CallNotPermittedException) without
 *                    even attempting the network call, for `wait-duration`.
 *                    Then it goes HALF_OPEN and lets a few test calls
 *                    through to see if the gateway recovered.
 * 3. Retry        - for the calls that DO go through, retries transient
 *                    failures with backoff before giving up.
 * The fallbackMethod on @CircuitBreaker is what runs when the circuit is
 * open OR all retries are exhausted - it converts the raw exception into
 * our domain-specific PaymentGatewayException.
 */
@Component
@Slf4j
public class MockPaymentGatewayClient {

    @RateLimiter(name = "paymentGateway")
    @CircuitBreaker(name = "paymentGateway", fallbackMethod = "chargeFallback")
    @Retry(name = "paymentGateway")
    public GatewayChargeResult charge(UUID transactionId, BigDecimal amount, String currency) {
        simulateNetworkLatency();
        simulateRandomFailure();

        String reference = "gw_" + UUID.randomUUID().toString().substring(0, 12);
        log.info("Gateway accepted charge for transaction {} -> reference {}", transactionId, reference);
        return new GatewayChargeResult(reference, true, null);
    }

    /**
     * Fallback signature must mirror the original method plus a Throwable.
     * Instead of letting the raw exception propagate, we return a clean
     * "failed" result so the caller (PaymentService) can mark the
     * transaction FAILED and unwind the ledger cleanly, rather than crashing.
     */
    public GatewayChargeResult chargeFallback(UUID transactionId, BigDecimal amount, String currency, Throwable t) {
        log.warn("Gateway call failed/short-circuited for transaction {}: {}", transactionId, t.toString());
        return new GatewayChargeResult(null, false, t.getMessage());
    }

    private void simulateNetworkLatency() {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextInt(50, 300));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void simulateRandomFailure() {
        // ~15% simulated failure rate to exercise retry/circuit-breaker behavior in demos.
        if (ThreadLocalRandom.current().nextInt(100) < 15) {
            throw new PaymentGatewayException("Simulated gateway timeout");
        }
    }

    public record GatewayChargeResult(String gatewayReference, boolean success, String failureReason) {}
}
