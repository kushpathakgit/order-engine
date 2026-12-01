
package com.orderengine.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record PublishOrderEventRequest(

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

) {
}
