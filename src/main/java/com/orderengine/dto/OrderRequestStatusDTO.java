package com.orderengine.dto;

public record OrderRequestStatusDTO(
        String requestId,
        String status,
        Long orderId
) {
}