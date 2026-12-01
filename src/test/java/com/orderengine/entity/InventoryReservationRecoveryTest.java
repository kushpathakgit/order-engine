
package com.orderengine.entity;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class InventoryReservationRecoveryTest {

    private InventoryReservation createPendingReservation() {
        return new InventoryReservation(
                "recovery-test-reservation",
                13L,
                2,
                "recovery-test-idempotency",
                "recovery-test-hash",
                Instant.now().plusSeconds(300)
        );
    }

    @Test
    void shouldRejectStaleWorkerAfterRecoveryLeaseChanges() {

        InventoryReservation reservation = createPendingReservation();

        UUID firstWorkerToken = UUID.randomUUID();
        UUID secondWorkerToken = UUID.randomUUID();

        reservation.claimRecovery(
                firstWorkerToken,
                Instant.now().minusSeconds(1)
        );

        // Simulate a new worker receiving the recovery lease.
        reservation.claimRecovery(
                secondWorkerToken,
                Instant.now().plusSeconds(30)
        );

        assertThrows(
                IllegalStateException.class,
                () -> reservation.completeRecovery(firstWorkerToken)
        );

        assertEquals(secondWorkerToken, reservation.getRecoveryToken());

        // The current lease owner can still complete recovery.
        reservation.completeRecovery(secondWorkerToken);

        assertNull(reservation.getRecoveryToken());
        assertNull(reservation.getRecoveryLockedUntil());
    }

    @Test
    void shouldRejectWorkerWhoseRecoveryLeaseHasExpired() {

        InventoryReservation reservation = createPendingReservation();

        UUID workerToken = UUID.randomUUID();

        reservation.claimRecovery(
                workerToken,
                Instant.now().minusSeconds(1)
        );

        assertThrows(
                IllegalStateException.class,
                () -> reservation.requireRecoveryToken(workerToken)
        );
    }

    @Test
    void shouldScheduleRetryAndClearRecoveryLease() {

        InventoryReservation reservation = createPendingReservation();

        UUID workerToken = UUID.randomUUID();

        reservation.claimRecovery(
                workerToken,
                Instant.now().plusSeconds(30)
        );

        reservation.scheduleRecoveryRetry(
                workerToken,
                "Redis temporarily unavailable",
                Instant.now().plusSeconds(5)
        );

        assertNull(reservation.getRecoveryToken());
        assertNull(reservation.getRecoveryLockedUntil());

        assertEquals(
                "Redis temporarily unavailable",
                reservation.getLastRecoveryError()
        );

        assertNotNull(reservation.getNextRecoveryAt());
        assertTrue(
                reservation.getNextRecoveryAt().isAfter(Instant.now())
        );

        // The old worker cannot reuse the lease after retry scheduling.
        assertThrows(
                IllegalStateException.class,
                () -> reservation.requireRecoveryToken(workerToken)
        );
    }
}
