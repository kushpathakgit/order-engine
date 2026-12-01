
package com.orderengine.service;

import com.orderengine.entity.InventoryReservation;
import com.orderengine.repository.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationServiceFailurePathTest {

    @Mock
    private ReservationPersistenceService persistenceService;

    @Mock
    private RedisInventoryService inventoryService;

    @Mock
    private RedisLockService lockService;

    @Mock
    private ReservationRepository reservationRepository;

    private ReservationService reservationService;

    @BeforeEach
    void setUp() {
        reservationService = new ReservationService(
                persistenceService,
                inventoryService,
                lockService,
                reservationRepository
        );
    }

    @Test
    void shouldKeepReservationPendingWhenRedisInventoryFails() {

        Long productId = 13L;
        Integer quantity = 2;
        String reservationId = "test-reservation-redis-failure";
        String idempotencyKey = "redis-inventory-failure-test";
        String lockToken = "test-lock-token";

        InventoryReservation pendingReservation =
                new InventoryReservation(
                        reservationId,
                        productId,
                        quantity,
                        idempotencyKey,
                        "test-request-hash",
                        Instant.now().plusSeconds(300)
                );

        when(lockService.tryAcquire(
                eq(ReservationService.inventoryLockKey(productId)),
                eq(Duration.ofSeconds(60))
        )).thenReturn(lockToken);

        when(persistenceService.createOrGet(
                eq(productId),
                eq(quantity),
                eq(idempotencyKey),
                anyString()
        )).thenReturn(
                new ReservationPersistenceService.ReservationCreationData(
                        pendingReservation,
                        true
                )
        );

        when(inventoryService.reserveStockIdempotently(
                productId,
                quantity,
                reservationId
        )).thenThrow(
                new RedisConnectionFailureException(
                        "Redis became unavailable during reservation"
                )
        );

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> reservationService.createReservation(
                        new com.orderengine.dto.ReservationRequest(
                                productId,
                                quantity
                        ),
                        idempotencyKey
                )
        );

        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                exception.getStatusCode()
        );

        assertEquals(
                "Inventory service is temporarily unavailable",
                exception.getReason()
        );

        // The reservation remains PENDING for the recovery worker.
        assertEquals(
                com.orderengine.entity.ReservationStatus.PENDING,
                pendingReservation.getStatus()
        );

        // Persistence created the reservation before Redis was called.
        verify(persistenceService).createOrGet(
                eq(productId),
                eq(quantity),
                eq(idempotencyKey),
                anyString()
        );

        // Redis inventory was attempted exactly once.
        verify(inventoryService).reserveStockIdempotently(
                productId,
                quantity,
                reservationId
        );

        // The reservation must not be marked RESERVED or FAILED.
        verify(persistenceService, never()).markReserved(anyString());
        verify(persistenceService, never()).markFailed(anyString());

        // The acquired lock must be released even when Redis inventory fails.
        verify(lockService).release(
                ReservationService.inventoryLockKey(productId),
                lockToken
        );
    }
}
