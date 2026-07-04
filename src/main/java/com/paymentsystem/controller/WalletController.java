package com.paymentsystem.controller;

import com.paymentsystem.dto.response.WalletResponse;
import com.paymentsystem.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/wallets")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService walletService;

    @PostMapping
    public ResponseEntity<WalletResponse> createWallet(
            @RequestParam String userId,
            @RequestParam(defaultValue = "USD") String currency) {
        var wallet = walletService.createWallet(userId, currency);
        return ResponseEntity.status(HttpStatus.CREATED).body(WalletResponse.from(wallet));
    }

    @GetMapping("/{userId}")
    public ResponseEntity<WalletResponse> getWallet(@PathVariable String userId) {
        var wallet = walletService.getWallet(userId);
        return ResponseEntity.ok(WalletResponse.from(wallet));
    }
}
