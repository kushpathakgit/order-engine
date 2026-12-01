
package com.orderengine.service;

import com.orderengine.dto.OrderEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdempotentEventProcessor {

    private final JdbcTemplate jdbcTemplate;

    public IdempotentEventProcessor(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public boolean processOnce(
            String consumerGroup,
            OrderEvent event,
            String effectType
    ) {

        // Step 1: Try to register this event for this consumer group.
        // A duplicate event ID will not be inserted.
        int inserted = jdbcTemplate.update(
                """
                INSERT INTO processed_events
                    (consumer_group, event_id, event_type)
                VALUES (?, ?, ?)
                ON CONFLICT (consumer_group, event_id) DO NOTHING
                """,
                consumerGroup,
                event.eventId(),
                event.eventType()
        );

        // Step 2: If already registered, skip business processing.
        if (inserted == 0) {
            return false;
        }

        // Step 3: Record the business effect.
        // This happens in the same transaction as Step 1.
        jdbcTemplate.update(
                """
                INSERT INTO consumer_effects
                    (consumer_group, event_id, effect_type,
                     order_id, product_id, quantity, total_amount)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                consumerGroup,
                event.eventId(),
                effectType,
                event.orderId(),
                event.productId(),
                event.quantity(),
                event.totalAmount()
        );

        return true;
    }
}
