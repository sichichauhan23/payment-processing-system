package com.paymentsystem.repository;

import com.paymentsystem.model.entity.Wallet;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;
import java.util.UUID;

public interface WalletRepository extends JpaRepository<Wallet, UUID> {

    Optional<Wallet> findByUserId(String userId);

    /**
     * Pessimistic row lock used when we're about to debit/credit a wallet.
     * Combined with @Version optimistic locking on the entity, this gives us
     * belt-and-braces protection: the SELECT ... FOR UPDATE serializes
     * concurrent writers at the DB level, and the version column would still
     * catch anything that slipped through.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.userId = :userId")
    Optional<Wallet> findByUserIdForUpdate(String userId);
}
