
package com.orderengine.service;

import com.orderengine.dto.OrderEvent;
import com.orderengine.dto.OrderRequestEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

@Service
public class OutboxService {

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    public OutboxService(
            JdbcTemplate jdbcTemplate,
            ObjectMapper objectMapper
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    public UUID saveOrderCreatedEvent(OrderEvent event) {

        String payload = objectMapper.writeValueAsString(event);
        UUID eventId = event.eventId();

        jdbcTemplate.update("""
                INSERT INTO outbox_events (
                    id,
                    aggregate_type,
                    aggregate_id,
                    event_type,
                    payload,
                    status
                )
                VALUES (?, ?, ?, ?, CAST(? AS JSONB), 'PENDING')
                """,
                eventId,
                "ORDER",
                event.orderId().toString(),
                event.eventType(),
                payload
        );

        return eventId;
    }

    public UUID saveOrderRequestedEvent(OrderRequestEvent event) {

        String payload = objectMapper.writeValueAsString(event);
        UUID eventId = event.eventId();

        jdbcTemplate.update("""
                INSERT INTO outbox_events (
                    id,
                    aggregate_type,
                    aggregate_id,
                    event_type,
                    payload,
                    status
                )
                VALUES (?, ?, ?, ?, CAST(? AS JSONB), 'PENDING')
                """,
                eventId,
                "RESERVATION",
                event.reservationId(),
                event.eventType(),
                payload
        );

        return eventId;
    }
}
