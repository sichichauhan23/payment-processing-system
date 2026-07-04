package com.paymentsystem.repository;

import com.paymentsystem.model.entity.LedgerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    List<LedgerEntry> findByWalletIdOrderByCreatedAtDesc(UUID walletId);

    List<LedgerEntry> findByTransactionId(UUID transactionId);

    /**
     * Recomputes a wallet's balance directly from the ledger, treating
     * CREDIT as +amount and DEBIT as -amount. Used by the reconciliation
     * job to verify the cached Wallet.balance hasn't drifted from the
     * source of truth.
     */
    @Query("""
            SELECT COALESCE(SUM(
                CASE WHEN le.entryType = 'CREDIT' THEN le.amount ELSE -le.amount END
            ), 0)
            FROM LedgerEntry le
            WHERE le.walletId = :walletId
            """)
    BigDecimal computeBalanceFromLedger(UUID walletId);
}
