package com.paymentsystem.model.entity;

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
 * A Wallet holds a CACHED balance for fast reads.
 * The source of truth is always the sum of LedgerEntry rows for this wallet -
 * the balance column here is a denormalized snapshot kept in sync inside the
 * same DB transaction as the ledger entries, purely so we don't have to
 * SUM() the whole ledger on every balance check.
 *
 * @Version enables JPA optimistic locking so two concurrent updates to the
 * same wallet can't silently overwrite each other (classic race condition
 * in any balance-mutation system).
 */
@Entity
@Table(name = "wallets")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Wallet {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(nullable = false, unique = true)
    private String userId;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal balance;

    @Column(nullable = false, length = 3)
    private String currency;

    @Version
    private Long version;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;
}
