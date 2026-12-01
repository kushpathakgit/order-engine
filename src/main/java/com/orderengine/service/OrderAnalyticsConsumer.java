
package com.orderengine.service;

import com.orderengine.dto.OrderEvent;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

@Service
public class OrderAnalyticsConsumer {

    private static final Logger log =
            LoggerFactory.getLogger(OrderAnalyticsConsumer.class);

    private final ObjectMapper objectMapper;

    public OrderAnalyticsConsumer(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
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

            log.info("============ ANALYTICS CONSUMER ============");
            log.info("Analytics: New order received");
            log.info("Order ID: {}", event.orderId());
            log.info("Product ID: {}", event.productId());
            log.info("Quantity: {}", event.quantity());
            log.info("Total Amount: {}", event.totalAmount());
            log.info("Kafka Group: order-analytics-group");
            log.info("Partition: {}", record.partition());
            log.info("Offset: {}", record.offset());
            log.info("Thread: {}", Thread.currentThread().getName());
            log.info("============================================");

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
