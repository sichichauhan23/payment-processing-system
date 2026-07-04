package com.paymentsystem.dto.response;

import com.paymentsystem.model.entity.Transaction;
import com.paymentsystem.model.enums.TransactionStatus;
import com.paymentsystem.model.enums.TransactionType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransactionResponse {

    private UUID transactionId;
    private String idempotencyKey;
    private String userId;
    private TransactionType type;
    private TransactionStatus status;
    private BigDecimal amount;
    private String currency;
    private String gatewayReference;
    private String failureReason;
    private Instant createdAt;
    private boolean replayed;

    public static TransactionResponse from(Transaction tx, boolean replayed) {
        return TransactionResponse.builder()
                .transactionId(tx.getId())
                .idempotencyKey(tx.getIdempotencyKey())
                .userId(tx.getUserId())
                .type(tx.getType())
                .status(tx.getStatus())
                .amount(tx.getAmount())
                .currency(tx.getCurrency())
                .gatewayReference(tx.getGatewayReference())
                .failureReason(tx.getFailureReason())
                .createdAt(tx.getCreatedAt())
                .replayed(replayed)
                .build();
    }
}
