package com.orderengine.service;

import com.orderengine.dto.OrderRequestEvent;
import com.orderengine.dto.OrderResponseDTO;
import com.orderengine.entity.InventoryReservation;
import com.orderengine.repository.ReservationRepository;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

@Component
public class OrderRequestWorker {

    private final ObjectMapper objectMapper;
    private final ReservationConfirmationService confirmationService;
    private final OrderRequestStatusService statusService;

    public OrderRequestWorker(
            ObjectMapper objectMapper,
            ReservationConfirmationService confirmationService,
            OrderRequestStatusService statusService
    ) {
        this.objectMapper = objectMapper;
        this.confirmationService = confirmationService;
        this.statusService = statusService;
    }

    @KafkaListener(
            topics = "${app.kafka.topic.order-events}",
            groupId = "${app.kafka.consumer.order-request-group}",
            concurrency = "${spring.kafka.listener.concurrency}"
    )
    public void consume(ConsumerRecord<String, String> record)
            throws Exception {

        OrderRequestEvent event =
                objectMapper.readValue(
                        record.value(),
                        OrderRequestEvent.class
                );

        // This worker only owns ORDER_REQUESTED events.
        if (!"ORDER_REQUESTED".equals(event.eventType())) {
            return;
        }

        // This operation is idempotent: if the reservation was
        // already confirmed, the existing order is returned.
        OrderResponseDTO order =
                confirmationService.confirmReservation(
                        event.reservationId()
                );

        statusService.markCompleted(
                event.reservationId(),
                order.orderId()
        );
    }
}