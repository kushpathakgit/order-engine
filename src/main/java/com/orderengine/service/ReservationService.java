package com.orderengine.service;

import com.orderengine.dto.ReservationCreationResult;
import com.orderengine.dto.ReservationRequest;
import com.orderengine.dto.ReservationResponse;
import com.orderengine.entity.InventoryReservation;
import com.orderengine.entity.ReservationStatus;
import com.orderengine.exception.InvalidIdempotencyKeyException;
import com.orderengine.repository.ReservationRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;

@Service
public class ReservationService {

    private static final Duration INVENTORY_LOCK_TTL = Duration.ofSeconds(60);

    private final ReservationPersistenceService persistenceService;
    private final RedisInventoryService inventoryService;
    private final RedisLockService lockService;
    private final ReservationRepository reservationRepository;

    public ReservationService(
            ReservationPersistenceService persistenceService,
            RedisInventoryService inventoryService,
            RedisLockService lockService,
            ReservationRepository reservationRepository) {
        this.persistenceService = persistenceService;
        this.inventoryService = inventoryService;
        this.lockService = lockService;
        this.reservationRepository = reservationRepository;
    }

    public ReservationCreationResult createReservation(
            ReservationRequest request,
            String idempotencyKey) {

        validateIdempotencyKey(idempotencyKey);
        validateRequest(request);

        String lockKey = inventoryLockKey(request.productId());
        String token = acquireInventoryLock(lockKey);

        try {
            String requestHash = generateRequestHash(request);

            // The lock covers PostgreSQL PENDING creation, Redis deduction,
            // and PostgreSQL RESERVED transition. Recovery uses the same lock.
            var data = persistenceService.createOrGet(
                    request.productId(),
                    request.quantity(),
                    idempotencyKey,
                    requestHash
            );

            InventoryReservation reservation = data.reservation();

            if (reservation.getStatus() != ReservationStatus.PENDING) {
                return new ReservationCreationResult(
                        ReservationResponse.from(reservation),
                        data.created()
                );
            }

            Long result;
            try {
                result = inventoryService.reserveStockIdempotently(
                        reservation.getProductId(),
                        reservation.getQuantity(),
                        reservation.getReservationId()
                );
            } catch (DataAccessException ex) {
                // Keep PENDING. The recovery worker can retry idempotently.
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Inventory service is temporarily unavailable",
                        ex
                );
            }

            if (result == null) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Inventory service returned no result"
                );
            }

            if (result == 0L) {
                InventoryReservation failed =
                        persistenceService.markFailed(reservation.getReservationId());

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Insufficient inventory. Reservation status: "
                                + failed.getStatus()
                );
            }

            if (result == -1L) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Inventory has not been initialized in Redis"
                );
            }

            if (result == -2L) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Reservation marker does not match the requested quantity"
                );
            }

            if (result != 1L && result != 2L) {
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "Unexpected inventory reservation result: " + result
                );
            }

            InventoryReservation reserved =
                    persistenceService.markReserved(reservation.getReservationId());

            return new ReservationCreationResult(
                    ReservationResponse.from(reserved),
                    data.created()
            );

        } finally {
            lockService.release(lockKey, token);
        }
    }

    public ReservationResponse releaseReservation(String reservationId) {

        InventoryReservation current = reservationRepository.findById(reservationId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Reservation not found: " + reservationId
                ));

        String lockKey = inventoryLockKey(current.getProductId());
        String token = acquireInventoryLock(lockKey);

        try {
            InventoryReservation reservation =
                    persistenceService.beginRelease(reservationId);

            if (reservation.getStatus() == ReservationStatus.RELEASED) {
                return ReservationResponse.from(reservation);
            }

            Long result;
            try {
                result = inventoryService.releaseStock(
                        reservation.getProductId(),
                        reservation.getQuantity(),
                        reservation.getReservationId()
                );
            } catch (DataAccessException ex) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Could not release inventory; retry the operation",
                        ex
                );
            }

            if (result == null || result == -1L || result == -3L) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Redis reservation or inventory key is missing; reconciliation required"
                );
            }

            if (result == -2L) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Redis reservation marker does not match the database reservation"
                );
            }

            if (result != 1L && result != 2L) {
                throw new ResponseStatusException(
                        HttpStatus.INTERNAL_SERVER_ERROR,
                        "Unexpected inventory release result: " + result
                );
            }

            InventoryReservation released =
                    persistenceService.completeRelease(reservationId);

            return ReservationResponse.from(released);

        } finally {
            lockService.release(lockKey, token);
        }
    }

    public void retryPendingReservation(
            String reservationId,
            Long productId,
            Integer quantity) {

        String lockKey = inventoryLockKey(productId);
        String token = acquireInventoryLock(lockKey);

        try {
            Long result = inventoryService.reserveStockIdempotently(
                    productId, quantity, reservationId
            );

            if (result == null) {
                throw new IllegalStateException("Redis returned no result");
            }

            if (result == 1L || result == 2L) {
                persistenceService.markReserved(reservationId);
            } else if (result == 0L) {
                persistenceService.markFailed(reservationId);
            } else if (result == -1L) {
                throw new IllegalStateException(
                        "Redis inventory is missing for product: " + productId);
            } else if (result == -2L) {
                throw new IllegalStateException(
                        "Redis reservation marker does not match the request");
            } else {
                throw new IllegalStateException(
                        "Unexpected Redis reservation result: " + result);
            }
        } finally {
            lockService.release(lockKey, token);
        }
    }

    private String acquireInventoryLock(String lockKey) {
        String token = lockService.tryAcquire(lockKey, INVENTORY_LOCK_TTL);
        if (token == null) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Could not acquire inventory coordination lock. Retry shortly."
            );
        }
        return token;
    }

    public static String inventoryLockKey(Long productId) {
        return "order-engine:lock:inventory:product:" + productId;
    }

    private void validateIdempotencyKey(String key) {
        if (key == null || key.isBlank() || key.length() > 100) {
            throw new InvalidIdempotencyKeyException(
                    "Idempotency key must contain between 1 and 100 characters");
        }
    }

    private void validateRequest(ReservationRequest request) {
        if (request == null || request.productId() == null
                || request.productId() <= 0
                || request.quantity() == null
                || request.quantity() <= 0) {
            throw new IllegalArgumentException(
                    "Product ID and quantity must be positive");
        }
    }

    private String generateRequestHash(ReservationRequest request) {
        String value = request.productId() + ":" + request.quantity();

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(
                    "SHA-256 algorithm is unavailable", ex);
        }
    }
}
