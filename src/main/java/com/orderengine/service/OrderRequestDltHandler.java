
package com.orderengine.service;

import com.orderengine.dto.OrderRequestEvent;
import com.orderengine.entity.InventoryReservation;
import com.orderengine.entity.ReservationStatus;
import com.orderengine.repository.ReservationRepository;

import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

@Component
public class OrderRequestDltHandler {

    private static final Logger log =
            LoggerFactory.getLogger(OrderRequestDltHandler.class);

    private final ObjectMapper objectMapper;
    private final ReservationRepository reservationRepository;
    private final ReservationService reservationService;
    private final OrderRequestStatusService statusService;

    public OrderRequestDltHandler(
            ObjectMapper objectMapper,
            ReservationRepository reservationRepository,
            ReservationService reservationService,
            OrderRequestStatusService statusService
    ) {
        this.objectMapper = objectMapper;
        this.reservationRepository = reservationRepository;
        this.reservationService = reservationService;
        this.statusService = statusService;
    }


    @KafkaListener(
            topics = "${app.kafka.topic.order-events-dlt}",
            groupId = "order-request-dlt-handler",
            containerFactory = "orderRequestDltKafkaListenerContainerFactory"
    )

    public void handle(ConsumerRecord<String, String> record)
            throws Exception {

        OrderRequestEvent event = objectMapper.readValue(
                record.value(),
                OrderRequestEvent.class
        );

        if (!"ORDER_REQUESTED".equals(event.eventType())) {
            return;
        }

        InventoryReservation reservation =
                reservationRepository.findById(event.reservationId())
                        .orElse(null);

        if (reservation == null) {
            statusService.markFailed(event.reservationId());
            return;
        }

        // Confirmation may have succeeded before a later failure.
        // Never release inventory for an already-confirmed order.
        if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
            statusService.markCompleted(
                    event.reservationId(),
                    reservation.getOrderId()
            );
            return;
        }

        // Release reserved inventory before marking the request failed.
        if (reservation.getStatus() == ReservationStatus.RESERVED) {
            reservationService.releaseReservation(event.reservationId());
        }

        statusService.markFailed(event.reservationId());

        log.warn(
                "Order request moved to FAILED after Kafka retries. reservationId={}",
                event.reservationId()
        );
    }
}
