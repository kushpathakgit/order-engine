
package com.orderengine.service;

import com.orderengine.dto.OrderEvent;
import com.orderengine.dto.PublishOrderEventRequest;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Service;

import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Service
public class KafkaProducerService {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Value("${app.kafka.topic.order-events}")
    private String topic;

    public KafkaProducerService(
            KafkaTemplate<String, String> kafkaTemplate,
            ObjectMapper objectMapper
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper;
    }

    // Existing plain-string publishing method
    public CompletableFuture<SendResult<String, String>> publishMessage(
            String key,
            String message
    ) {
        return kafkaTemplate.send(topic, key, message);
    }

    // New structured OrderEvent publishing method
    public CompletableFuture<SendResult<String, String>> publishOrderEvent(
            PublishOrderEventRequest request
    ) {

        OrderEvent event = new OrderEvent(
                UUID.randomUUID(),
                "ORDER_CREATED",
                request.orderId(),
                request.productId(),
                request.quantity(),
                request.totalAmount(),
                Instant.now()
        );

        try {
            // Convert Java object into JSON
            String jsonMessage =
                    objectMapper.writeValueAsString(event);

            // Use orderId as the Kafka message key
            return kafkaTemplate.send(
                    topic,
                    event.orderId().toString(),
                    jsonMessage
            );

        } catch (Exception exception) {

            throw new IllegalStateException(
                    "Failed to serialize OrderEvent",
                    exception
            );
        }
    }
}
