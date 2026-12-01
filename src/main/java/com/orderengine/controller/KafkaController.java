
package com.orderengine.controller;

import com.orderengine.dto.KafkaMessageRequest;
import com.orderengine.dto.PublishOrderEventRequest;
import com.orderengine.service.KafkaProducerService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.kafka.support.SendResult;
import org.springframework.web.bind.annotation.*;

import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/kafka")
public class KafkaController {

    private final KafkaProducerService kafkaProducerService;

    public KafkaController(
            KafkaProducerService kafkaProducerService
    ) {
        this.kafkaProducerService = kafkaProducerService;
    }

    // Existing plain-string endpoint
    @PostMapping("/publish")
    public CompletableFuture<ResponseEntity<String>> publishMessage(
            @RequestBody KafkaMessageRequest request
    ) {

        return kafkaProducerService.publishMessage(
                request.key(),
                request.message()
        ).thenApply(result -> {

            int partition = result.getRecordMetadata().partition();
            long offset = result.getRecordMetadata().offset();

            return ResponseEntity.ok(
                    "Message published successfully! " +
                            "Partition: " + partition +
                            ", Offset: " + offset
            );

        }).exceptionally(exception ->
                ResponseEntity.internalServerError().body(
                        "Kafka publishing failed: " + exception.getMessage()
                )
        );
    }

    // New structured OrderEvent endpoint
    @PostMapping("/publish-order")
    public CompletableFuture<ResponseEntity<String>> publishOrderEvent(
            @Valid @RequestBody PublishOrderEventRequest request
    ) {

        return kafkaProducerService.publishOrderEvent(request)
                .thenApply(result -> {

                    int partition =
                            result.getRecordMetadata().partition();

                    long offset =
                            result.getRecordMetadata().offset();

                    return ResponseEntity.ok(
                            "Order event published successfully! " +
                                    "Partition: " + partition +
                                    ", Offset: " + offset
                    );

                }).exceptionally(exception ->
                        ResponseEntity.internalServerError().body(
                                "Order event publishing failed: " +
                                        exception.getMessage()
                        )
                );
    }
}
