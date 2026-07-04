package com.paymentsystem.service;

import com.paymentsystem.dto.request.PaymentRequest;
import com.paymentsystem.model.entity.Transaction;
import com.paymentsystem.model.enums.TransactionStatus;
import com.paymentsystem.model.enums.TransactionType;
import com.paymentsystem.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/*
 * NOTE ON ATOMICITY:
 * markSuccess() below also writes the ledger entry, in the SAME @Transactional
 * method. LedgerService.credit(...) is a different Spring bean, but since it's
 * called through its own proxy with default propagation (REQUIRED), it joins
 * the transaction already started here rather than opening a new one. That's
 * what guarantees "transaction row flips to SUCCESS" and "ledger entry is
 * written" either both happen or neither does - if the ledger write throws
 * (e.g. wallet not found), the whole transaction rolls back and the
 * transaction row stays PROCESSING for a retry/reconciliation job to pick up.
 */

/**
 * Deliberately a SEPARATE bean from PaymentService.
 *
 * Spring's @Transactional works via a proxy wrapping the bean. If
 * PaymentService called its own @Transactional methods via `this.foo()`,
 * the call would bypass the proxy entirely and the transaction annotation
 * would be silently ignored (a very common bug in real Spring codebases).
 * Pulling the transactional writes out into this dedicated bean, called
 * through normal Spring DI, means every call here genuinely goes through
 * the proxy and gets real transaction boundaries.
 */
@Service
@RequiredArgsConstructor
public class PaymentTransactionWriter {

    private final TransactionRepository transactionRepository;
    private final LedgerService ledgerService;

    @Transactional
    public Transaction createPendingTransaction(String idempotencyKey, PaymentRequest request) {
        Transaction transaction = Transaction.builder()
                .idempotencyKey(idempotencyKey)
                .userId(request.getUserId())
                .type(TransactionType.PAYMENT)
                .status(TransactionStatus.PENDING)
                .amount(request.getAmount())
                .currency(request.getCurrency())
                .build();
        return transactionRepository.save(transaction);
    }

    @Transactional
    public Transaction markProcessing(Transaction transaction) {
        transaction.setStatus(TransactionStatus.PROCESSING);
        return transactionRepository.save(transaction);
    }

    @Transactional
    public Transaction markFailed(Transaction transaction, String reason) {
        transaction.setStatus(TransactionStatus.FAILED);
        transaction.setFailureReason(reason);
        return transactionRepository.save(transaction);
    }

    /** Flips the transaction to SUCCESS and writes the ledger credit atomically - see class-level note above. */
    @Transactional
    public Transaction settleSuccess(Transaction transaction, String gatewayReference, PaymentRequest request) {
        transaction.setStatus(TransactionStatus.SUCCESS);
        transaction.setGatewayReference(gatewayReference);
        Transaction saved = transactionRepository.save(transaction);

        ledgerService.credit(
                request.getUserId(),
                saved.getId(),
                request.getAmount(),
                request.getCurrency(),
                request.getDescription() != null ? request.getDescription() : "Payment credited"
        );

        return saved;
    }
}
