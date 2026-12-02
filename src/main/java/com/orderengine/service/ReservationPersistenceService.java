package com.orderengine.service;

import com.orderengine.entity.InventoryReservation;
import com.orderengine.entity.ReservationStatus;
import com.orderengine.exception.IdempotencyKeyReuseException;
import com.orderengine.exception.ResourceNotFoundException;
import com.orderengine.repository.ProductRepository;
import com.orderengine.entity.Product;

import com.orderengine.repository.ReservationRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class ReservationPersistenceService {

    private final ReservationRepository reservationRepository;
    private final ProductRepository productRepository;
    private final RedisInventoryService redisInventoryService;

    public ReservationPersistenceService(
            ReservationRepository reservationRepository,
            ProductRepository productRepository,
            RedisInventoryService redisInventoryService) {

        this.reservationRepository = reservationRepository;
        this.productRepository = productRepository;
        this.redisInventoryService = redisInventoryService;
    }

    @Transactional
    public ReservationCreationData createOrGet(
            Long productId,
            Integer quantity,
            String idempotencyKey,
            String requestHash) {

        if (!productRepository.existsById(productId)) {
            throw new ResourceNotFoundException(
                    "Product not found with id: " + productId);
        }

        String reservationId = UUID.randomUUID().toString();

        int inserted = reservationRepository.tryCreateReservation(
                reservationId,
                productId,
                quantity,
                idempotencyKey,
                requestHash
        );

        InventoryReservation reservation;

        if (inserted == 1) {
            reservation = reservationRepository.findById(reservationId)
                    .orElseThrow(() -> new IllegalStateException(
                            "Created reservation could not be found"));
        } else {
            reservation = reservationRepository
                    .findByIdempotencyKey(idempotencyKey)
                    .orElseThrow(() -> new IllegalStateException(
                            "Conflicting reservation could not be found"));

            if (!reservation.getRequestHash().equals(requestHash)) {
                throw new IdempotencyKeyReuseException(
                        "Idempotency key was already used with a different request");
            }
        }

        return new ReservationCreationData(reservation, inserted == 1);
    }

    @Transactional
    public InventoryReservation markReserved(String reservationId) {

        InventoryReservation reservation =
                reservationRepository.findByIdForUpdate(reservationId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Reservation not found: " + reservationId));

        if (reservation.getStatus() == ReservationStatus.PENDING) {
            reservation.markReserved();
        } else if (reservation.getStatus() != ReservationStatus.RESERVED
                && reservation.getStatus() != ReservationStatus.CONFIRMED) {
            throw new IllegalStateException(
                    "Cannot reserve inventory for reservation in state: "
                            + reservation.getStatus());
        }

        return reservation;
    }

    @Transactional
    public InventoryReservation markFailed(String reservationId) {

        InventoryReservation reservation =
                reservationRepository.findByIdForUpdate(reservationId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Reservation not found: " + reservationId));

        // Only a still-pending reservation can be marked failed.
        if (reservation.getStatus() == ReservationStatus.PENDING) {
            reservation.fail();
        }

        return reservation;
    }

    @Transactional
    public InventoryReservation beginRelease(String reservationId) {

        InventoryReservation reservation =
                reservationRepository.findByIdForUpdate(reservationId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Reservation not found: " + reservationId));

        if (reservation.getStatus() == ReservationStatus.RESERVED) {
            reservation.markReleasing();
        } else if (reservation.getStatus() != ReservationStatus.RELEASING
                && reservation.getStatus() != ReservationStatus.RELEASED) {
            throw new IllegalStateException(
                    "Cannot release reservation in state: "
                            + reservation.getStatus());
        }

        return reservation;
    }

    @Transactional
    public InventoryReservation completeRelease(String reservationId) {

        InventoryReservation reservation =
                reservationRepository.findByIdForUpdate(reservationId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Reservation not found: " + reservationId));

        if (reservation.getStatus() == ReservationStatus.RELEASING) {
            reservation.markReleased();
        } else if (reservation.getStatus() != ReservationStatus.RELEASED) {
            throw new IllegalStateException(
                    "Cannot complete release in state: "
                            + reservation.getStatus());
        }

        return reservation;
    }

    @Transactional
    public List<ExpiryTask> claimExpiredReservations(int batchSize) {

        if (batchSize <= 0) {
            throw new IllegalArgumentException(
                    "Batch size must be greater than zero");
        }

        List<InventoryReservation> reservations =
                reservationRepository.findExpiredReservationsForUpdate(
                        Instant.now(), batchSize);

        List<ExpiryTask> tasks = new ArrayList<>();

        for (InventoryReservation reservation : reservations) {
            // Serialize the RESERVED -> EXPIRING transition with inventory
            // reconstruction, which takes the same product row lock.
            productRepository.findByIdForUpdate(reservation.getProductId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Product not found: " + reservation.getProductId()));

            reservation.markExpiring();

            tasks.add(new ExpiryTask(
                    reservation.getReservationId(),
                    reservation.getProductId(),
                    reservation.getQuantity()
            ));
        }

        return tasks;
    }

    @Transactional
    public InventoryReservation completeExpiry(String reservationId) {

        InventoryReservation reservation =
                reservationRepository.findByIdForUpdate(reservationId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Reservation not found: " + reservationId));

        if (reservation.getStatus() == ReservationStatus.EXPIRING) {
            reservation.markExpired();
        } else if (reservation.getStatus() != ReservationStatus.EXPIRED) {
            throw new IllegalStateException(
                    "Cannot complete expiry from status: "
                            + reservation.getStatus());
        }

        return reservation;
    }

    @Transactional
    public void rebuildRedisInventory(Long productId) {

        // Lock the PostgreSQL product row so stock cannot
        // change while Redis inventory is being reconstructed.
        Product product = productRepository.findByIdForUpdate(productId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found: " + productId));

        if (product.getAvailableStock() == null) {
            throw new IllegalStateException(
                    "Product stock is null: " + productId);
        }

        // Only RESERVED reservations reduce currently available stock.
        List<InventoryReservation> activeReservations =
                reservationRepository.findByProductIdAndStatus(
                        productId,
                        ReservationStatus.RESERVED
                );

        Long result = redisInventoryService.rebuildInventory(
                productId,
                product.getAvailableStock(),
                activeReservations
        );

        if (result == null || result != 1L) {
            throw new IllegalStateException(
                    "Redis inventory reconstruction failed for product "
                            + productId + ". Result: " + result);
        }
    }

    public record ExpiryTask(
            String reservationId,
            Long productId,
            Integer quantity
    ) {}

    public record ReservationCreationData(
            InventoryReservation reservation,
            boolean created
    ) {}

    @Transactional
    public List<RecoveryTask> claimStuckReservations(
            Instant cutoff,
            int batchSize
    ) {
        if (batchSize <= 0) {
            throw new IllegalArgumentException(
                    "Batch size must be positive"
            );
        }

        List<ReservationStatus> recoverableStatuses = List.of(
                ReservationStatus.PENDING,
                ReservationStatus.RELEASING,
                ReservationStatus.EXPIRING
        );

        List<RecoveryTask> tasks = new ArrayList<>();

        Instant now = Instant.now();
        Instant leaseUntil = now.plusSeconds(30);

        for (ReservationStatus status : recoverableStatuses) {

            int remaining = batchSize - tasks.size();

            if (remaining <= 0) {
                break;
            }

            List<InventoryReservation> reservations =
                    reservationRepository.findRecoverableReservationsForUpdate(
                            status.name(),
                            cutoff,
                            remaining
                    );

            for (InventoryReservation reservation : reservations) {

                UUID token = UUID.randomUUID();

                reservation.claimRecovery(token, leaseUntil);

                tasks.add(new RecoveryTask(
                        reservation.getReservationId(),
                        reservation.getProductId(),
                        reservation.getQuantity(),
                        reservation.getStatus(),
                        token,
                        reservation.getRecoveryAttempts()
                ));
            }
        }

        return tasks;
    }


    @Transactional
    public void completePendingRecovery(
            String reservationId,
            UUID recoveryToken
    ) {
        InventoryReservation reservation =
                reservationRepository.findByIdForUpdate(reservationId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Reservation not found: " + reservationId
                        ));

        reservation.requireRecoveryToken(recoveryToken);

        if (reservation.getStatus() != ReservationStatus.PENDING) {
            throw new IllegalStateException(
                    "Reservation is no longer pending"
            );
        }

        reservation.markReserved();
        reservation.completeRecovery(recoveryToken);
    }

    @Transactional
    public void completeReleaseRecovery(
            String reservationId,
            UUID recoveryToken
    ) {
        InventoryReservation reservation =
                reservationRepository.findByIdForUpdate(reservationId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Reservation not found: " + reservationId
                        ));

        reservation.requireRecoveryToken(recoveryToken);

        if (reservation.getStatus() != ReservationStatus.RELEASING) {
            throw new IllegalStateException(
                    "Reservation is no longer releasing"
            );
        }

        reservation.markReleased();
        reservation.completeRecovery(recoveryToken);
    }

    @Transactional
    public void completeExpiryRecovery(
            String reservationId,
            UUID recoveryToken
    ) {
        InventoryReservation reservation =
                reservationRepository.findByIdForUpdate(reservationId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Reservation not found: " + reservationId
                        ));

        reservation.requireRecoveryToken(recoveryToken);

        if (reservation.getStatus() != ReservationStatus.EXPIRING) {
            throw new IllegalStateException(
                    "Reservation is no longer expiring"
            );
        }

        reservation.markExpired();
        reservation.completeRecovery(recoveryToken);
    }


    @Transactional
    public void scheduleRecoveryFailure(
            String reservationId,
            UUID recoveryToken,
            String error
    ) {
        InventoryReservation reservation =
                reservationRepository.findByIdForUpdate(reservationId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Reservation not found: " + reservationId
                        ));

        // A stale worker must not schedule another worker's retry.
        reservation.requireRecoveryToken(recoveryToken);

        int attempts = reservation.getRecoveryAttempts();

        long delaySeconds = Math.min(
                1L << Math.min(attempts, 6),
                60L
        );

        Instant retryAt = Instant.now().plusSeconds(delaySeconds);

        reservation.scheduleRecoveryRetry(
                recoveryToken,
                error,
                retryAt
        );
    }

    @Transactional
    public void failPendingRecovery(
            String reservationId,
            UUID recoveryToken
    ) {
        InventoryReservation reservation =
                reservationRepository.findByIdForUpdate(reservationId)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Reservation not found: " + reservationId
                        ));

        reservation.requireRecoveryToken(recoveryToken);

        if (reservation.getStatus() != ReservationStatus.PENDING) {
            throw new IllegalStateException(
                    "Reservation is no longer pending"
            );
        }

        reservation.fail();
        reservation.completeRecovery(recoveryToken);
    }

}