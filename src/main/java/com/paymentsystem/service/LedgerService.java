package com.paymentsystem.service;

import com.paymentsystem.exception.InsufficientFundsException;
import com.paymentsystem.exception.WalletNotFoundException;
import com.paymentsystem.model.entity.LedgerEntry;
import com.paymentsystem.model.entity.Wallet;
import com.paymentsystem.model.enums.EntryType;
import com.paymentsystem.repository.LedgerEntryRepository;
import com.paymentsystem.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Owns every mutation of wallet balances. This is the ONLY class allowed to
 * change Wallet.balance - every change is paired with an immutable
 * LedgerEntry row so the ledger and the cached balance never drift apart.
 *
 * Double-entry invariant: a single transfer of money produces two entries
 * (a DEBIT on the source wallet and a CREDIT on the destination wallet)
 * whose amounts match. For simple deposits/withdrawals against an external
 * gateway, one side is a virtual "external" leg we don't store a wallet
 * for - what matters for the CV/interview story is that every balance
 * change is provably reconstructable from the ledger.
 */
@Service
@RequiredArgsConstructor
public class LedgerService {

    private final WalletRepository walletRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final WalletService walletService;

    @Transactional
    public LedgerEntry credit(String userId, UUID transactionId, BigDecimal amount, String currency, String description) {
        Wallet wallet = walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new WalletNotFoundException("No wallet for user " + userId));

        BigDecimal newBalance = wallet.getBalance().add(amount);
        wallet.setBalance(newBalance);
        walletRepository.save(wallet);

        LedgerEntry entry = LedgerEntry.builder()
                .transactionId(transactionId)
                .walletId(wallet.getId())
                .entryType(EntryType.CREDIT)
                .amount(amount)
                .balanceAfter(newBalance)
                .currency(currency)
                .description(description)
                .build();

        LedgerEntry saved = ledgerEntryRepository.save(entry);
        walletService.evictCache(userId);
        return saved;
    }

    @Transactional
    public LedgerEntry debit(String userId, UUID transactionId, BigDecimal amount, String currency, String description) {
        Wallet wallet = walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new WalletNotFoundException("No wallet for user " + userId));

        if (wallet.getBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException(
                    "Wallet balance " + wallet.getBalance() + " is less than requested debit " + amount);
        }

        BigDecimal newBalance = wallet.getBalance().subtract(amount);
        wallet.setBalance(newBalance);
        walletRepository.save(wallet);

        LedgerEntry entry = LedgerEntry.builder()
                .transactionId(transactionId)
                .walletId(wallet.getId())
                .entryType(EntryType.DEBIT)
                .amount(amount)
                .balanceAfter(newBalance)
                .currency(currency)
                .description(description)
                .build();

        LedgerEntry saved = ledgerEntryRepository.save(entry);
        walletService.evictCache(userId);
        return saved;
    }

    /** Recomputes balance straight from the ledger - used for reconciliation/audit, ignores the cached Wallet.balance. */
    @Transactional(readOnly = true)
    public BigDecimal reconcileBalance(UUID walletId) {
        return ledgerEntryRepository.computeBalanceFromLedger(walletId);
    }
}
