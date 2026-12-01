package com.orderengine.worker;

import com.orderengine.service.RedisInventoryService;
import com.orderengine.service.RedisLockService;
import com.orderengine.service.ReservationPersistenceService;
import com.orderengine.service.ReservationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;

@Component
public class ReservationExpiryWorker {

    private static final Logger log =
            LoggerFactory.getLogger(ReservationExpiryWorker.class);

    private static final Duration INVENTORY_LOCK_TTL = Duration.ofSeconds(60);

    private final ReservationPersistenceService persistenceService;
    private final RedisInventoryService inventoryService;
    private final RedisLockService lockService;

    public ReservationExpiryWorker(
            ReservationPersistenceService persistenceService,
            RedisInventoryService inventoryService,
            RedisLockService lockService) {
        this.persistenceService = persistenceService;
        this.inventoryService = inventoryService;
        this.lockService = lockService;
    }

    @Scheduled(fixedDelayString = "${reservation.expiry.worker-delay-ms:5000}")
    public void processExpiredReservations() {
        List<ReservationPersistenceService.ExpiryTask> tasks =
                persistenceService.claimExpiredReservations(50);

        for (ReservationPersistenceService.ExpiryTask task : tasks) {
            processSingleReservation(task);
        }
    }

    private void processSingleReservation(
            ReservationPersistenceService.ExpiryTask task) {

        String lockKey = ReservationService.inventoryLockKey(task.productId());
        String token = lockService.tryAcquire(lockKey, INVENTORY_LOCK_TTL);

        if (token == null) {
            // The row remains EXPIRING. ReservationRecoveryWorker can recover it.
            log.debug("Inventory lock busy; expiry deferred for {}",
                    task.reservationId());
            return;
        }

        try {
            Long result = inventoryService.releaseStock(
                    task.productId(),
                    task.quantity(),
                    task.reservationId());

            if (result != null && (result == 1L || result == 2L)) {
                persistenceService.completeExpiry(task.reservationId());
                log.info("Reservation {} expired successfully",
                        task.reservationId());
                return;
            }

            log.warn("Could not expire reservation {}. Redis result: {}",
                    task.reservationId(), result);

        } catch (DataAccessException ex) {
            log.error("Redis failure while expiring reservation {}",
                    task.reservationId(), ex);
        } catch (Exception ex) {
            log.error("Unexpected error while expiring reservation {}",
                    task.reservationId(), ex);
        } finally {
            lockService.release(lockKey, token);
        }
    }
}
