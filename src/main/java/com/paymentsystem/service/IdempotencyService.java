package com.paymentsystem.service;

import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * Fast-path duplicate detection using Redis SETNX (set-if-not-exists).
 *
 * Why both Redis AND a DB unique constraint on idempotency_key?
 * - Redis SETNX is atomic and sub-millisecond, so it stops the overwhelming
 *   majority of duplicate/retry requests before they ever touch Postgres.
 * - But Redis is not the durable source of truth - if Redis restarts or a
 *   key gets evicted early, a duplicate could slip through. The Postgres
 *   UNIQUE constraint on transactions.idempotency_key is what makes
 *   double-processing actually impossible, not just unlikely.
 *
 * TTL is set to 24h: long enough to cover realistic client retry windows
 * (mobile app retries, network partition recovery) without keeping every
 * key forever.
 */
@Service
@RequiredArgsConstructor
public class IdempotencyService {

    private static final Duration LOCK_TTL = Duration.ofHours(24);
    private static final String KEY_PREFIX = "idempotency:payment:";

    private final StringRedisTemplate redisTemplate;

    /**
     * Attempts to acquire the idempotency lock for this key.
     * @return true if this is the first time we've seen this key (caller should proceed),
     *         false if it's a duplicate (caller should look up the existing result instead).
     */
    public boolean tryAcquire(String idempotencyKey) {
        Boolean acquired = redisTemplate.opsForValue()
                .setIfAbsent(redisKey(idempotencyKey), "PROCESSING", LOCK_TTL);
        return Boolean.TRUE.equals(acquired);
    }

    public void markComplete(String idempotencyKey) {
        redisTemplate.opsForValue().set(redisKey(idempotencyKey), "COMPLETE", LOCK_TTL);
    }

    /** Release the lock early if processing failed before touching the DB, so a genuine retry isn't blocked for 24h. */
    public void release(String idempotencyKey) {
        redisTemplate.delete(redisKey(idempotencyKey));
    }

    private String redisKey(String idempotencyKey) {
        return KEY_PREFIX + idempotencyKey;
    }
}
