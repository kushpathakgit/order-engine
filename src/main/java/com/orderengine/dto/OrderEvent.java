
package com.orderengine.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record OrderEvent(
        UUID eventId,
        String eventType,
        Long orderId,
        Long productId,
        Integer quantity,
        BigDecimal totalAmount,
        Instant createdAt
) {
}
