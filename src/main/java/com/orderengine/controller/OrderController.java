package com.orderengine.controller;

import com.orderengine.dto.OrderRequestEvent;
import com.orderengine.dto.OrderRequestStatusDTO;
import com.orderengine.dto.ReservationCreationResult;
import com.orderengine.dto.ReservationRequest;
import com.orderengine.service.OrderRequestStatusService;
import com.orderengine.service.OutboxService;
import com.orderengine.service.ReservationService;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final ReservationService reservationService;
    private final OutboxService outboxService;
    private final OrderRequestStatusService statusService;

    private final com.orderengine.service.OrderService orderService;

    public OrderController(
            ReservationService reservationService,
            OutboxService outboxService,
            OrderRequestStatusService statusService,
            com.orderengine.service.OrderService orderService
    ) {
        this.reservationService = reservationService;
        this.outboxService = outboxService;
        this.statusService = statusService;
        this.orderService = orderService;
    }

    // Asynchronous order creation
    @PostMapping
    public ResponseEntity<OrderRequestStatusDTO> createOrder(
            @RequestBody @jakarta.validation.Valid ReservationRequest request,
            @RequestHeader("Idempotency-Key") String idempotencyKey
    ) {

        ReservationCreationResult result =
                reservationService.createReservation(
                        request,
                        idempotencyKey
                );

        String requestId =
                result.reservation().reservationId();

        // An existing request may already be processing or completed.
        OrderRequestStatusDTO existingStatus =
                statusService.getStatus(requestId);

        if (existingStatus != null) {
            return ResponseEntity.accepted().body(existingStatus);
        }

        // Save the event before publishing its PENDING status.
        OrderRequestEvent event = new OrderRequestEvent(
                UUID.randomUUID(),
                "ORDER_REQUESTED",
                requestId,
                result.reservation().productId(),
                result.reservation().quantity(),
                Instant.now()
        );

        outboxService.saveOrderRequestedEvent(event);

        statusService.markPending(requestId);

        return ResponseEntity
                .status(HttpStatus.ACCEPTED)
                .body(new OrderRequestStatusDTO(
                        requestId,
                        "PENDING",
                        null
                ));
    }

    // Poll asynchronous order request
    @GetMapping("/requests/{requestId}")
    public ResponseEntity<OrderRequestStatusDTO> getOrderRequestStatus(
            @PathVariable String requestId
    ) {

        OrderRequestStatusDTO status =
                statusService.getStatus(requestId);

        if (status == null) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(status);
    }

    // Existing order listing API
    @GetMapping
    public ResponseEntity<List<com.orderengine.dto.OrderResponseDTO>> getAllOrders() {
        return ResponseEntity.ok(orderService.getAllOrders());
    }

    // Existing order lookup API
    @GetMapping("/{id}")
    public ResponseEntity<com.orderengine.dto.OrderResponseDTO> getOrderById(
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(orderService.getOrderById(id));
    }
}