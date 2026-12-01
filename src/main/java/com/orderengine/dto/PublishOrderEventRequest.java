
package com.orderengine.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.UUID;

public record PublishOrderEventRequest(

        // Optional: supply the same ID to test duplicate delivery
        UUID eventId,

        @NotNull
        @Positive
        Long orderId,

        @NotNull
        @Positive
        Long productId,

        @NotNull
        @Positive
        Integer quantity,

        @NotNull
        @Positive
        BigDecimal totalAmount
) {}
