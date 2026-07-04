package com.paymentsystem;

import com.paymentsystem.dto.request.PaymentRequest;
import com.paymentsystem.dto.response.TransactionResponse;
import com.paymentsystem.repository.TransactionRepository;
import com.paymentsystem.service.PaymentService;
import com.paymentsystem.service.WalletService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The core claim of this whole project is "retries never cause a double
 * charge." This test proves it by firing the SAME idempotency key at
 * PaymentService from 10 concurrent threads simultaneously and asserting
 * only one Transaction row (and therefore one ledger credit) ever gets
 * created.
 */
@SpringBootTest
@Testcontainers
class PaymentIdempotencyIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("paymentsystem_test")
            .withUsername("test")
            .withPassword("test");

    @Container
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.6.0"));

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private WalletService walletService;

    @Autowired
    private TransactionRepository transactionRepository;

    private String userId;

    @BeforeEach
    void setUp() {
        userId = "user_" + UUID.randomUUID();
        walletService.createWallet(userId, "USD");
    }

    @Test
    void concurrentRequestsWithSameIdempotencyKey_onlyChargeOnce() throws InterruptedException {
        String idempotencyKey = "idem_" + UUID.randomUUID();
        PaymentRequest request = PaymentRequest.builder()
                .userId(userId)
                .amount(new BigDecimal("100.00"))
                .currency("USD")
                .description("Concurrent retry test")
                .build();

        int threadCount = 10;
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        List<TransactionResponse> responses = new java.util.concurrent.CopyOnWriteArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            pool.submit(() -> {
                try {
                    startGate.await();
                    responses.add(paymentService.processPayment(idempotencyKey, request));
                } catch (Exception ignored) {
                    // A minority of racers may see a transient lock-contention
                    // exception; what matters is the DB end-state, checked below.
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startGate.countDown(); // release all threads at once
        doneLatch.await(30, TimeUnit.SECONDS);
        pool.shutdown();

        long transactionCount = transactionRepository.findAll().stream()
                .filter(tx -> tx.getIdempotencyKey().equals(idempotencyKey))
                .count();

        assertThat(transactionCount)
                .as("Exactly one Transaction row should exist for this idempotency key, no matter how many concurrent retries hit it")
                .isEqualTo(1);
    }
}
