package com.orderengine.service;

import com.orderengine.dto.InventoryReconciliationResponse;
import com.orderengine.entity.ReservationStatus;
import com.orderengine.entity.Product;
import com.orderengine.exception.ResourceNotFoundException;
import com.orderengine.repository.ProductRepository;
import com.orderengine.repository.ReservationRepository;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class InventoryReconciliationService {

    private static final List<ReservationStatus> TRANSITIONAL_STATUSES =
            List.of(
                    ReservationStatus.PENDING,
                    ReservationStatus.RELEASING,
                    ReservationStatus.EXPIRING
            );

    private final ProductRepository productRepository;
    private final ReservationRepository reservationRepository;
    private final RedisInventoryService inventoryService;

    public InventoryReconciliationService(
            ProductRepository productRepository,
            ReservationRepository reservationRepository,
            RedisInventoryService inventoryService) {
        this.productRepository = productRepository;
        this.reservationRepository = reservationRepository;
        this.inventoryService = inventoryService;
    }

    @Transactional(readOnly = true)
    public InventoryReconciliationResponse reconcile(Long productId) {

        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found: " + productId));

        long activeReservedQuantity =
                reservationRepository.sumQuantityByProductIdAndStatus(
                        productId, ReservationStatus.RESERVED);

        long expectedRedisStock =
                product.getAvailableStock() - activeReservedQuantity;

        Integer actualRedisStock;
        try {
            actualRedisStock = inventoryService.getAvailableStock(productId);
        } catch (DataAccessException ex) {
            return new InventoryReconciliationResponse(
                    productId,
                    product.getAvailableStock(),
                    activeReservedQuantity,
                    toIntOrNull(expectedRedisStock),
                    null,
                    null,
                    "REDIS_UNAVAILABLE",
                    "Could not connect to Redis. Reconciliation was not completed."
            );
        }

        long transitionalCount =
                reservationRepository.countByProductIdAndStatuses(
                        productId, TRANSITIONAL_STATUSES);

        if (transitionalCount > 0) {
            return new InventoryReconciliationResponse(
                    productId,
                    product.getAvailableStock(),
                    activeReservedQuantity,
                    toIntOrNull(expectedRedisStock),
                    actualRedisStock,
                    null,
                    "INDETERMINATE",
                    "Transitional reservations exist. Retry after they complete."
            );
        }

        if (expectedRedisStock < 0) {
            return new InventoryReconciliationResponse(
                    productId,
                    product.getAvailableStock(),
                    activeReservedQuantity,
                    toIntOrNull(expectedRedisStock),
                    actualRedisStock,
                    null,
                    "DATABASE_INCONSISTENT",
                    "Active reservations exceed PostgreSQL available stock."
            );
        }

        if (actualRedisStock == null) {
            return new InventoryReconciliationResponse(
                    productId,
                    product.getAvailableStock(),
                    activeReservedQuantity,
                    (int) expectedRedisStock,
                    null,
                    null,
                    "REDIS_MISSING",
                    "Redis inventory key is missing."
            );
        }

        long difference = expectedRedisStock - actualRedisStock;

        return new InventoryReconciliationResponse(
                productId,
                product.getAvailableStock(),
                activeReservedQuantity,
                (int) expectedRedisStock,
                actualRedisStock,
                (int) difference,
                difference == 0 ? "MATCH" : "MISMATCH",
                difference == 0
                        ? "PostgreSQL and Redis inventory are consistent."
                        : "Redis inventory differs from expected inventory."
        );
    }

    private Integer toIntOrNull(long value) {
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            return null;
        }
        return (int) value;
    }
}
