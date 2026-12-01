
package com.orderengine.service;

import com.orderengine.dto.OrderEvent;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class OrderAnalyticsConsumer {

    private static final Logger log =
            LoggerFactory.getLogger(OrderAnalyticsConsumer.class);

    private final ObjectMapper objectMapper;
    private final IdempotentEventProcessor eventProcessor;

    @Value("${app.kafka.consumer.analytics-group}")
    private String consumerGroup;

    public OrderAnalyticsConsumer(
            ObjectMapper objectMapper,
            IdempotentEventProcessor eventProcessor
    ) {
        this.objectMapper = objectMapper;
        this.eventProcessor = eventProcessor;
    }

    @KafkaListener(
            topics = "${app.kafka.topic.order-events}",
            groupId = "${app.kafka.consumer.analytics-group}",
            concurrency = "${spring.kafka.listener.concurrency}"
    )
    public void consumeOrderEvent(ConsumerRecord<String, String> record) {

        String message = record.value();

        try {
            // Ignore older plain-text test messages
            if (!message.trim().startsWith("{")) {
                log.info("Analytics consumer ignoring legacy message: {}", message);
                return;
            }

            OrderEvent event =
                    objectMapper.readValue(message, OrderEvent.class);

            boolean processed = eventProcessor.processOnce(
                    consumerGroup,
                    event,
                    "ANALYTICS_RECORDED"
            );

            if (!processed) {
                log.info(
                        "DUPLICATE ANALYTICS EVENT SKIPPED. Event ID: {}",
                        event.eventId()
                );
                return;
            }

            log.info("============ ANALYTICS PROCESSED ============");
            log.info("Analytics record created for order: {}", event.orderId());
            log.info("Total Amount: {}", event.totalAmount());
            log.info("Event ID: {}", event.eventId());
            log.info("Consumer Group: {}", consumerGroup);
            log.info("Partition: {}", record.partition());
            log.info("Offset: {}", record.offset());
            log.info("==============================================");

        } catch (Exception exception) {
            log.error(
                    "Analytics processing failed. Partition: {}, Offset: {}",
                    record.partition(),
                    record.offset(),
                    exception
            );

            throw new IllegalStateException(
                    "Analytics event processing failed",
                    exception
            );
        }
    }
}
