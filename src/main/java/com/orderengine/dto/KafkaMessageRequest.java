package com.orderengine.dto;

public record KafkaMessageRequest(
        String key,
        String message
) {
}