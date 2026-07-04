package com.paymentsystem.controller;

import com.paymentsystem.dto.request.PaymentRequest;
import com.paymentsystem.dto.response.TransactionResponse;
import com.paymentsystem.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentService paymentService;

    /**
     * Idempotency-Key is a REQUIRED header, following the convention used
     * by Stripe/Razorpay/GitHub APIs. Clients generate a unique key per
     * logical operation (e.g. a UUID created once when the user taps "Pay")
     * and resend the SAME key on every retry of that same operation. That
     * is what lets us tell "the user clicked pay twice" (two different
     * keys - both charged) apart from "the network dropped the response
     * and the client retried" (same key - only charged once).
     */
    @Operation(summary = "Process a payment, idempotently keyed by the Idempotency-Key header")
    @PostMapping
    public ResponseEntity<TransactionResponse> processPayment(
            @Parameter(description = "Client-generated unique key for this logical payment attempt", required = true)
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody PaymentRequest request) {

        TransactionResponse response = paymentService.processPayment(idempotencyKey, request);
        HttpStatus status = response.isReplayed() ? HttpStatus.OK : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(response);
    }
}
