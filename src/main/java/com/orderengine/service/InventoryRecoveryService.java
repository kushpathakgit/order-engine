package com.orderengine.service;

import com.orderengine.entity.InventoryReservation;
import com.orderengine.entity.ReservationStatus;
import com.orderengine.entity.Product;
import com.orderengine.exception.ResourceNotFoundException;
import com.orderengine.repository.ProductRepository;
import com.orderengine.repository.ReservationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.util.List;

@Service
public class InventoryRecoveryService {

    private static final Duration INVENTORY_LOCK_TTL = Duration.ofSeconds(60);

    private static final List<ReservationStatus> TRANSITIONAL_STATUSES =
            List.of(
                    ReservationStatus.PENDING,
                    ReservationStatus.RELEASING,
                    ReservationStatus.EXPIRING
            );

    private final ProductRepository productRepository;
    private final ReservationRepository reservationRepository;
    private final RedisInventoryService inventoryService;
    private final RedisLockService lockService;

    public InventoryRecoveryService(
            ProductRepository productRepository,
            ReservationRepository reservationRepository,
            RedisInventoryService inventoryService,
            RedisLockService lockService) {
        this.productRepository = productRepository;
        this.reservationRepository = reservationRepository;
        this.inventoryService = inventoryService;
        this.lockService = lockService;
    }

    @Transactional
    public void recoverProductInventory(Long productId) {

        if (productId == null || productId <= 0) {
            throw new IllegalArgumentException("Product ID must be positive");
        }

        String lockKey = ReservationService.inventoryLockKey(productId);
        String token = lockService.tryAcquire(lockKey, INVENTORY_LOCK_TTL);

        if (token == null) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Inventory is busy or Redis is unavailable. Retry recovery."
            );
        }

        try {
            Product product = productRepository.findByIdForUpdate(productId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Product not found: " + productId));

            long transitionalCount =
                    reservationRepository.countByProductIdAndStatuses(
                            productId,
                            TRANSITIONAL_STATUSES
                    );

            if (transitionalCount > 0) {
                throw new IllegalStateException(
                        "Cannot recover inventory while "
                                + transitionalCount
                                + " transitional reservation(s) exist");
            }

            List<InventoryReservation> activeReservations =
                    reservationRepository.findByProductIdAndStatus(
                            productId,
                            ReservationStatus.RESERVED
                    );

            long reservedQuantity = activeReservations.stream()
                    .mapToLong(InventoryReservation::getQuantity)
                    .sum();

            if (reservedQuantity > product.getAvailableStock()) {
                throw new IllegalStateException(
                        "Active reservations exceed PostgreSQL stock. "
                                + "PostgreSQL stock=" + product.getAvailableStock()
                                + ", reserved=" + reservedQuantity);
            }

            Long result = inventoryService.rebuildInventory(
                    productId,
                    product.getAvailableStock(),
                    activeReservations
            );

            if (result == null || result != 1L) {
                throw new IllegalStateException(
                        "Redis inventory recovery failed. Result: " + result);
            }
        } finally {
            lockService.release(lockKey, token);
        }
    }
}
