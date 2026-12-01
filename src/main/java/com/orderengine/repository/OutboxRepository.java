package com.orderengine.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Repository
public class OutboxRepository {

    private final JdbcTemplate jdbcTemplate;

    public OutboxRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Claims a batch in a short PostgreSQL transaction.
     * SKIP LOCKED allows multiple publisher instances to claim different rows.
     */
    @Transactional
    public List<Map<String, Object>> claimBatch(int batchSize) {

        if (batchSize <= 0) {
            throw new IllegalArgumentException("Batch size must be positive");
        }

        return jdbcTemplate.queryForList("""
            WITH candidates AS (
                SELECT id
                FROM outbox_events
                WHERE
                    (
                        status = 'PENDING'
                        AND next_attempt_at <= CURRENT_TIMESTAMP
                    )
                    OR
                    (
                        status = 'PROCESSING'
                        AND locked_until < CURRENT_TIMESTAMP
                    )
                ORDER BY created_at
                LIMIT ?
                FOR UPDATE SKIP LOCKED
            )
            UPDATE outbox_events AS event
            SET
                status = 'PROCESSING',
                lock_token = gen_random_uuid(),
                locked_until = CURRENT_TIMESTAMP + INTERVAL '60 seconds',
                attempts = attempts + 1
            FROM candidates
            WHERE event.id = candidates.id
            RETURNING
                event.id,
                event.aggregate_id,
                event.payload::TEXT AS payload,
                event.lock_token,
                event.attempts
            """, batchSize);
    }

    public void markPublished(UUID eventId, UUID lockToken) {
        jdbcTemplate.update("""
            UPDATE outbox_events
            SET
                status = 'PUBLISHED',
                published_at = CURRENT_TIMESTAMP,
                locked_until = NULL,
                lock_token = NULL,
                last_error = NULL
            WHERE id = ?
              AND status = 'PROCESSING'
              AND lock_token = ?
            """, eventId, lockToken);
    }

    public void scheduleRetry(
            UUID eventId,
            UUID lockToken,
            String errorMessage) {

        jdbcTemplate.update("""
            UPDATE outbox_events
            SET
                status = 'PENDING',
                next_attempt_at =
                    CURRENT_TIMESTAMP +
                    (
                        LEAST(300, POWER(2, LEAST(attempts, 8)))
                        * INTERVAL '1 second'
                    ),
                locked_until = NULL,
                lock_token = NULL,
                last_error = ?
            WHERE id = ?
              AND status = 'PROCESSING'
              AND lock_token = ?
            """, errorMessage, eventId, lockToken);
    }
}
