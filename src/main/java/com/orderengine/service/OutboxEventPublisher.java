
package com.orderengine.service;

import com.orderengine.repository.OutboxRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Component
public class OutboxEventPublisher {

    private static final Logger log =
            LoggerFactory.getLogger(OutboxEventPublisher.class);

    private final OutboxRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final String orderEventsTopic;

    public OutboxEventPublisher(
            OutboxRepository outboxRepository,
            KafkaTemplate<String, String> kafkaTemplate,
            @Value("${app.kafka.topic.order-events}") String orderEventsTopic
    ) {
        this.outboxRepository = outboxRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.orderEventsTopic = orderEventsTopic;
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms:1000}")
    public void publishPendingEvents() {

        List<Map<String, Object>> events =
                outboxRepository.claimBatch(20);

        for (Map<String, Object> event : events) {
            publishOne(event);
        }
    }

    private void publishOne(Map<String, Object> event) {

        UUID eventId = (UUID) event.get("id");
        UUID lockToken = (UUID) event.get("lock_token");

        String orderId = event.get("aggregate_id").toString();
        String payload = (String) event.get("payload");

        try {
            // Wait for Kafka's acknowledgement before marking the row published.
            kafkaTemplate.send(
                    orderEventsTopic,
                    orderId,
                    payload
            ).get(10, TimeUnit.SECONDS);

            outboxRepository.markPublished(eventId, lockToken);

            log.info(
                    "Outbox event published successfully. eventId={}, orderId={}",
                    eventId,
                    orderId
            );

        } catch (Exception ex) {

            String errorMessage = ex.getMessage();

            if (errorMessage == null || errorMessage.isBlank()) {
                errorMessage = ex.getClass().getSimpleName();
            }

            outboxRepository.scheduleRetry(
                    eventId,
                    lockToken,
                    errorMessage
            );

            log.error(
                    "Outbox event publication failed. eventId={}, orderId={}",
                    eventId,
                    orderId,
                    ex
            );
        }
    }
}
