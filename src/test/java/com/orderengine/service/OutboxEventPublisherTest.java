
package com.orderengine.service;

import com.orderengine.repository.OutboxRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.kafka.core.KafkaTemplate;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OutboxEventPublisherTest {

    @Mock
    private OutboxRepository outboxRepository;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @Test
    void shouldScheduleRetryWhenKafkaPublishingFails() throws Exception {

        UUID eventId = UUID.randomUUID();
        UUID lockToken = UUID.randomUUID();

        String orderId = "123";
        String payload = "{\"event\":\"ORDER_CREATED\"}";

        Map<String, Object> event = Map.of(
                "id", eventId,
                "aggregate_id", 123L,
                "payload", payload,
                "lock_token", lockToken,
                "attempts", 1
        );

        when(outboxRepository.claimBatch(20))
                .thenReturn(List.of(event));

        CompletableFuture<org.springframework.kafka.support.SendResult<String, String>>
                failedFuture = new CompletableFuture<>();

        failedFuture.completeExceptionally(
                new RuntimeException("Kafka broker unavailable")
        );

        when(kafkaTemplate.send(
                "order-events",
                orderId,
                payload
        )).thenReturn(failedFuture);

        OutboxEventPublisher publisher = new OutboxEventPublisher(
                outboxRepository,
                kafkaTemplate,
                "order-events"
        );

        // The publisher handles the failure internally.
        assertDoesNotThrow(publisher::publishPendingEvents);

        ArgumentCaptor<String> errorCaptor =
                ArgumentCaptor.forClass(String.class);

        verify(outboxRepository).scheduleRetry(
                eq(eventId),
                eq(lockToken),
                errorCaptor.capture()
        );

        assertTrue(
                errorCaptor.getValue().contains("Kafka broker unavailable"),
                "Retry should preserve the Kafka failure reason"
        );

        // Failed publishing must never mark the event as published.
        verify(outboxRepository, never()).markPublished(
                any(UUID.class),
                any(UUID.class)
        );
    }
}
