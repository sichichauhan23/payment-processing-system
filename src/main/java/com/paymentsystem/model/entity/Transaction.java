package com.paymentsystem.model.entity;

import com.paymentsystem.model.enums.TransactionStatus;
import com.paymentsystem.model.enums.TransactionType;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A Transaction is the "header" record for one payment attempt.
 *
 * idempotencyKey is UNIQUE at the DB level - that constraint is the real
 * safety net. The Redis idempotency check (see IdempotencyService) is an
 * optimization to short-circuit duplicate requests fast, without hitting
 * Postgres, but the DB unique constraint is what actually guarantees we
 * can never double-process even if two requests race past the Redis check
 * at the exact same millisecond.
 */
@Entity
@Table(name = "transactions", indexes = {
        @Index(name = "idx_transactions_idempotency_key", columnList = "idempotencyKey", unique = true),
        @Index(name = "idx_transactions_status", columnList = "status")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Transaction {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, unique = true, length = 128)
    private String idempotencyKey;

    @Column(nullable = false)
    private String userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionStatus status;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false, length = 3)
    private String currency;

    /** ID returned by the (mock) external payment gateway, once we have one. */
    private String gatewayReference;

    /** Free-text reason if the transaction failed. */
    private String failureReason;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;
}
