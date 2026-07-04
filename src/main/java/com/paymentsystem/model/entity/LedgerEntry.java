package com.paymentsystem.model.entity;

import com.paymentsystem.model.enums.EntryType;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * One row in the immutable, append-only ledger.
 *
 * Double-entry rule: every Transaction produces at least two LedgerEntry rows
 * whose amounts sum to zero when DEBITs are negative and CREDITs are positive
 * (or, equivalently, sum(debits) == sum(credits)). Rows are NEVER updated or
 * deleted - to reverse a transaction you insert new, opposite entries. This
 * gives us a full, tamper-evident audit trail: at any point you can replay
 * every entry for a wallet and re-derive its balance from scratch.
 */
@Entity
@Table(name = "ledger_entries", indexes = {
        @Index(name = "idx_ledger_wallet_id", columnList = "walletId"),
        @Index(name = "idx_ledger_transaction_id", columnList = "transactionId")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LedgerEntry {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false)
    private UUID transactionId;

    @Column(nullable = false)
    private UUID walletId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private EntryType entryType;

    /** Always stored as a positive number; entryType determines direction. */
    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal balanceAfter;

    @Column(nullable = false, length = 3)
    private String currency;

    private String description;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;
}
