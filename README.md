# Payment Processing System

An idempotent payment processing API with double-entry wallet ledger,
event-driven notifications via Kafka, and resilience patterns (circuit
breaker, retry, rate limiting) for a mock third-party payment gateway.

## Stack

- Java 17, Spring Boot 3
- PostgreSQL (system of record) + Flyway migrations
- Redis (idempotency locks + balance cache)
- Kafka (transaction lifecycle events)
- Resilience4j (circuit breaker, retry, rate limiter)
- Docker Compose (full local stack)
- Testcontainers (integration tests against real Postgres + Kafka)

## Why this exists

Three problems come up constantly in real payment systems, and this project
implements working solutions to each:

1. **Double-charging on retry.** Clients retry failed/timed-out requests.
   Without protection, a retry can charge the user twice. Solved with an
   `Idempotency-Key` header, checked first in Redis (fast path) and
   backstopped by a `UNIQUE` constraint in Postgres (the real guarantee).
2. **Balance consistency under concurrency.** Two simultaneous debits on the
   same wallet can race and corrupt the balance. Solved with row-level
   locking (`SELECT ... FOR UPDATE`) plus optimistic version checks, and by
   never trusting a cached balance - it's always derivable from the
   append-only ledger.
3. **Downstream gateway instability.** A third-party payment gateway will
   occasionally be slow or fail outright. Solved with Resilience4j: retry
   transient failures with backoff, then trip a circuit breaker to stop
   hammering a struggling dependency, with a clean fallback response either
   way.

## Architecture

```
Client --Idempotency-Key--> PaymentController --> PaymentService
                                                       |
                             +-------------------------+-------------------------+
                             |                                                   |
                      IdempotencyService                                 MockPaymentGatewayClient
                      (Redis SETNX lock)                          (circuit breaker + retry + rate limit)
                             |                                                   |
                      PaymentTransactionWriter  <---------------------  gateway result
                      (atomic: transaction status + ledger entry)
                             |
                      LedgerService --> Postgres (wallets, ledger_entries)
                             |
                      TransactionEventProducer --> Kafka topic: transaction-events
                                                       |
                                              TransactionEventConsumer
                                              (notification-service group)
```

Gateway status updates that arrive asynchronously (bank transfers, 3DS,
etc.) come in through `POST /api/v1/webhooks/gateway`, deduplicated by
`gatewayEventId` the same way inbound payments are deduplicated by
`idempotencyKey`.

## Running it

**Requirements:** Docker + Docker Compose. That's it - Postgres, Redis,
Kafka, and the app itself all run in containers.

```bash
docker compose up --build
```

Wait for the `payment-app` container to log `Started PaymentSystemApplication`.
The API is then live at `http://localhost:8080`. Swagger UI is at
`http://localhost:8080/swagger-ui.html`.

## Try it

1. Create a wallet:
```bash
curl -X POST "http://localhost:8080/api/v1/wallets?userId=user123&currency=USD"
```

2. Make a payment (note the `Idempotency-Key` header):
```bash
curl -X POST http://localhost:8080/api/v1/payments \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: $(uuidgen)" \
  -d '{"userId":"user123","amount":50.00,"currency":"USD","description":"Test payment"}'
```

3. Retry the EXACT same request (same Idempotency-Key value) - you'll get
   back the same transaction, `"replayed": true`, and the wallet is only
   credited once. Check the balance:
```bash
curl http://localhost:8080/api/v1/wallets/user123
```

4. Watch the logs (`docker compose logs -f app`) to see the Kafka consumer
   picking up the transaction event.

## Running the tests

```bash
mvn test
```

`PaymentIdempotencyIntegrationTest` spins up real Postgres and Kafka
containers via Testcontainers, fires 10 concurrent requests at
`PaymentService` using the **same** idempotency key, and asserts exactly
one `Transaction` row is created - proving the double-charge protection
actually holds under concurrency, not just in theory.

## Design notes worth knowing for a walkthrough

- `PaymentTransactionWriter` is a separate bean from `PaymentService`
  specifically to avoid Spring's `@Transactional` self-invocation pitfall
  (calling an `@Transactional` method on `this` bypasses the proxy and
  silently drops the transaction boundary).
- Ledger entries are append-only - balances are never edited directly by
  business logic outside `LedgerService`, and reversals are new opposing
  entries, never deletions. This gives a full audit trail.
- `resilience4j` config (window size, failure threshold, wait duration) is
  externalized in `application.yml`, not hardcoded, so it can be tuned per
  environment without a redeploy.
