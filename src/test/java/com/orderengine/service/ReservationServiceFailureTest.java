
package com.orderengine.service;

import com.orderengine.dto.ReservationRequest;
import com.orderengine.repository.ReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationServiceFailureTest {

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
    void shouldRejectReservationWhenInventoryLockCannotBeAcquired() {

        Long productId = 13L;
        ReservationRequest request = new ReservationRequest(productId, 2);

        when(lockService.tryAcquire(
                ReservationService.inventoryLockKey(productId),
                Duration.ofSeconds(60)
        )).thenReturn(null);

        ResponseStatusException exception = assertThrows(
                ResponseStatusException.class,
                () -> reservationService.createReservation(
                        request,
                        "redis-lock-failure-test"
                )
        );

        assertEquals(
                HttpStatus.SERVICE_UNAVAILABLE,
                exception.getStatusCode()
        );

        assertEquals(
                "Could not acquire inventory coordination lock. Retry shortly.",
                exception.getReason()
        );

        // No database reservation should be created.
        verifyNoInteractions(persistenceService);

        // No Redis stock deduction should be attempted.
        verifyNoInteractions(inventoryService);

        // The reservation lookup repository should not be used.
        verifyNoInteractions(reservationRepository);

        // No lock was acquired, so there is no token to release.
        verify(lockService, never()).release(
                anyString(),
                anyString()
        );
    }
}
