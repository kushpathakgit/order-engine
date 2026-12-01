package com.orderengine.service;

import com.orderengine.dto.OrderEvent;
import com.orderengine.dto.OrderResponseDTO;
import com.orderengine.entity.CustomerOrder;
import com.orderengine.entity.InventoryReservation;
import com.orderengine.entity.OrderStatus;
import com.orderengine.entity.Product;
import com.orderengine.entity.ReservationStatus;
import com.orderengine.exception.InsufficientStockException;
import com.orderengine.exception.InvalidReservationStateException;
import com.orderengine.exception.ResourceNotFoundException;
import com.orderengine.repository.OrderRepository;
import com.orderengine.repository.ProductRepository;
import com.orderengine.repository.ReservationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class ReservationConfirmationService {

    private static final Duration INVENTORY_LOCK_TTL = Duration.ofSeconds(60);

    private final ReservationRepository reservationRepository;
    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final OutboxService outboxService;
    private final RedisLockService lockService;

    public ReservationConfirmationService(
            ReservationRepository reservationRepository,
            ProductRepository productRepository,
            OrderRepository orderRepository,
            OutboxService outboxService,
            RedisLockService lockService) {
        this.reservationRepository = reservationRepository;
        this.productRepository = productRepository;
        this.orderRepository = orderRepository;
        this.outboxService = outboxService;
        this.lockService = lockService;
    }

    @Transactional
    public OrderResponseDTO confirmReservation(String reservationId) {

        // Read the immutable product ID without taking a row lock first.
        // Every operation follows the same lock order: Redis product lock,
        // reservation row lock, then product row lock.
        InventoryReservation initial =
                reservationRepository.findById(reservationId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Reservation not found: " + reservationId));

        String lockKey =
                ReservationService.inventoryLockKey(initial.getProductId());
        String token = lockService.tryAcquire(lockKey, INVENTORY_LOCK_TTL);

        if (token == null) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Inventory is busy or Redis is unavailable. Retry confirmation."
            );
        }

        try {
            InventoryReservation reservation =
                    reservationRepository.findByIdForUpdate(reservationId)
                            .orElseThrow(() -> new ResourceNotFoundException(
                                    "Reservation not found: " + reservationId));

            if (reservation.getStatus() == ReservationStatus.CONFIRMED) {
                if (reservation.getOrderId() == null) {
                    throw new IllegalStateException(
                            "Confirmed reservation has no order ID");
                }
                return orderRepository.findById(reservation.getOrderId())
                        .map(OrderResponseDTO::from)
                        .orElseThrow(() -> new IllegalStateException(
                                "Order linked to reservation was not found"));
            }

            if (reservation.getStatus() != ReservationStatus.RESERVED) {
                throw new InvalidReservationStateException(
                        "Cannot confirm reservation in status: "
                                + reservation.getStatus());
            }

            if (reservation.getExpiresAt() == null
                    || !reservation.getExpiresAt().isAfter(Instant.now())) {
                throw new InvalidReservationStateException(
                        "Reservation has expired and cannot be confirmed");
            }

            Product product = productRepository
                    .findByIdForUpdate(reservation.getProductId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Product not found: " + reservation.getProductId()));

            int quantity = reservation.getQuantity();

            if (product.getAvailableStock() < quantity) {
                throw new InsufficientStockException(
                        "Insufficient database inventory for product: "
                                + product.getName());
            }

            product.setAvailableStock(product.getAvailableStock() - quantity);

            BigDecimal totalAmount = product.getPrice()
                    .multiply(BigDecimal.valueOf(quantity));

            CustomerOrder order = new CustomerOrder();
            order.setProduct(product);
            order.setQuantity(quantity);
            order.setUnitPrice(product.getPrice());
            order.setTotalAmount(totalAmount);
            order.setStatus(OrderStatus.CONFIRMED);

            CustomerOrder savedOrder = orderRepository.save(order);
            reservation.confirm(savedOrder.getId());

            // Same PostgreSQL transaction as product stock, order, and reservation.
            OrderEvent event = new OrderEvent(
                    UUID.randomUUID(),
                    "ORDER_CREATED",
                    savedOrder.getId(),
                    product.getId(),
                    quantity,
                    totalAmount,
                    Instant.now()
            );

            outboxService.saveOrderCreatedEvent(event);

            return OrderResponseDTO.from(savedOrder);

        } finally {
            lockService.release(lockKey, token);
        }
    }
}
