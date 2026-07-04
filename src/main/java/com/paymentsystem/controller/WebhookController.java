package com.paymentsystem.controller;

import com.paymentsystem.dto.request.GatewayWebhookPayload;
import com.paymentsystem.service.WebhookService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Simulates the endpoint a real gateway would call back into. In production
 * this would also verify an HMAC signature header before trusting the
 * payload - omitted here since there's no real gateway signing anything,
 * but worth mentioning out loud if asked about it in an interview.
 */
@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private final WebhookService webhookService;

    @PostMapping("/gateway")
    public ResponseEntity<Void> receiveGatewayWebhook(@Valid @RequestBody GatewayWebhookPayload payload) {
        webhookService.handleWebhook(payload);
        return ResponseEntity.ok().build();
    }
}
