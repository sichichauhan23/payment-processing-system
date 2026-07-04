package com.paymentsystem.service;

import com.paymentsystem.exception.WalletNotFoundException;
import com.paymentsystem.model.entity.Wallet;
import com.paymentsystem.repository.WalletRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * Balance reads are cached in Redis (@Cacheable) since wallet balance is
 * read far more often than it changes. Any write path that touches a
 * wallet's balance (LedgerService.credit/debit) evicts the cache entry so
 * reads never serve a stale balance for more than one request cycle.
 */
@Service
@RequiredArgsConstructor
public class WalletService {

    private final WalletRepository walletRepository;

    @Transactional
    public Wallet createWallet(String userId, String currency) {
        return walletRepository.findByUserId(userId).orElseGet(() ->
                walletRepository.save(Wallet.builder()
                        .userId(userId)
                        .balance(BigDecimal.ZERO)
                        .currency(currency)
                        .build()));
    }

    @Cacheable(value = "walletBalances", key = "#userId")
    @Transactional(readOnly = true)
    public Wallet getWallet(String userId) {
        return walletRepository.findByUserId(userId)
                .orElseThrow(() -> new WalletNotFoundException("No wallet for user " + userId));
    }

    @CacheEvict(value = "walletBalances", key = "#userId")
    public void evictCache(String userId) {
        // Called after any balance-mutating operation.
    }
}
