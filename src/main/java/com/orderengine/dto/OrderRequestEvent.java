package com.orderengine.dto;

import java.time.Instant;
import java.util.UUID;

public record OrderRequestEvent(
        UUID eventId,
        String eventType,
        String reservationId,
        Long productId,
        Integer quantity,
        Instant createdAt
) {
}