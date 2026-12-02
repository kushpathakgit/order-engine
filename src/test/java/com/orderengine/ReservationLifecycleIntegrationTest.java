
package com.orderengine;

import com.orderengine.config.AbstractIntegrationTest;
import com.orderengine.dto.OrderResponseDTO;
import com.orderengine.dto.ProductRequestDTO;
import com.orderengine.dto.ProductResponseDTO;
import com.orderengine.dto.ReservationCreationResult;
import com.orderengine.dto.ReservationRequest;
import com.orderengine.dto.ReservationResponse;
import com.orderengine.entity.InventoryReservation;
import com.orderengine.entity.ReservationStatus;
import com.orderengine.exception.IdempotencyKeyReuseException;
import com.orderengine.repository.ProductRepository;
import com.orderengine.repository.ReservationRepository;
import com.orderengine.service.ProductService;
import com.orderengine.service.RedisInventoryService;
import com.orderengine.service.ReservationConfirmationService;
import com.orderengine.service.ReservationService;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ReservationLifecycleIntegrationTest
        extends AbstractIntegrationTest {

    @Autowired
    private ProductService productService;

    @Autowired
    private ReservationService reservationService;

    @Autowired
    private ReservationConfirmationService confirmationService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ReservationRepository reservationRepository;

    @Autowired
    private RedisInventoryService redisInventoryService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long createProduct(int stock) {

        ProductResponseDTO product =
                productService.createProduct(
                        new ProductRequestDTO(
                                "Integration Test Product "
                                        + UUID.randomUUID(),
                                new BigDecimal("100.00"),
                                stock
                        )
                );

        return product.id();
    }

    @Test
    void shouldCreateReservationAndDeductRedisInventory() {

        Long productId = createProduct(10);

        ReservationCreationResult result =
                reservationService.createReservation(
                        new ReservationRequest(productId, 3),
                        UUID.randomUUID().toString()
                );

        ReservationResponse response = result.reservation();

        assertTrue(result.created());
        assertNotNull(response.reservationId());

        assertEquals(
                ReservationStatus.RESERVED,
                response.status()
        );

        // PostgreSQL stock is deducted only during confirmation.
        assertEquals(
                10,
                productRepository.findById(productId)
                        .orElseThrow()
                        .getAvailableStock()
        );

        // Redis stock is deducted when the reservation is created.
        assertEquals(
                7,
                redisInventoryService.getAvailableStock(productId)
        );

        InventoryReservation reservation =
                reservationRepository.findById(response.reservationId())
                        .orElseThrow();

        assertEquals(
                ReservationStatus.RESERVED,
                reservation.getStatus()
        );
    }

    @Test
    void shouldHandleIdempotentReservationRequests() {

        Long productId = createProduct(10);

        String idempotencyKey = UUID.randomUUID().toString();

        ReservationCreationResult first =
                reservationService.createReservation(
                        new ReservationRequest(productId, 2),
                        idempotencyKey
                );

        // Same key and same payload must return the original reservation.
        ReservationCreationResult retry =
                reservationService.createReservation(
                        new ReservationRequest(productId, 2),
                        idempotencyKey
                );

        assertTrue(first.created());
        assertFalse(retry.created());

        assertEquals(
                first.reservation().reservationId(),
                retry.reservation().reservationId()
        );

        assertEquals(
                8,
                redisInventoryService.getAvailableStock(productId)
        );

        // Same key with a different payload must be rejected.
        assertThrows(
                IdempotencyKeyReuseException.class,
                () -> reservationService.createReservation(
                        new ReservationRequest(productId, 3),
                        idempotencyKey
                )
        );

        // Neither retry nor rejected request may deduct more inventory.
        assertEquals(
                8,
                redisInventoryService.getAvailableStock(productId)
        );
    }


    @Test
    void shouldNotOversellDuringConcurrentReservations()
            throws Exception {

        int initialStock = 5;
        int totalRequests = 20;

        Long productId = createProduct(initialStock);

        ExecutorService executor =
                Executors.newFixedThreadPool(totalRequests);

        CountDownLatch ready =
                new CountDownLatch(totalRequests);

        CountDownLatch start =
                new CountDownLatch(1);

        List<Future<Boolean>> futures =
                new java.util.ArrayList<>();

        try {
            for (int i = 0; i < totalRequests; i++) {

                // One stable key per logical request, including retries.
                String idempotencyKey = UUID.randomUUID().toString();

                Future<Boolean> future = executor.submit(() -> {

                    ready.countDown();
                    start.await();

                    int maxAttempts = 30;

                    for (int attempt = 0; attempt < maxAttempts; attempt++) {

                        try {
                            ReservationCreationResult result =
                                    reservationService.createReservation(
                                            new ReservationRequest(productId, 1),
                                            idempotencyKey
                                    );

                            return result.reservation().status()
                                    == ReservationStatus.RESERVED;

                        } catch (ResponseStatusException ex) {

                            int status = ex.getStatusCode().value();
                            String reason = ex.getReason();

                            // Expected business rejection: no inventory left.
                            if (status == 409
                                    && reason != null
                                    && reason.startsWith(
                                    "Insufficient inventory.")) {
                                return false;
                            }

                            // Retry only the known non-blocking lock contention.
                            boolean lockContention =
                                    status == 503
                                            && reason != null
                                            && reason.startsWith(
                                            "Could not acquire inventory coordination lock.");

                            if (!lockContention) {
                                throw ex;
                            }

                            if (attempt == maxAttempts - 1) {
                                throw ex;
                            }

                            // Bounded backoff: 10ms, 20ms ... capped at 100ms.
                            Thread.sleep(Math.min(10L * (attempt + 1), 100L));
                        }
                    }

                    throw new IllegalStateException(
                            "Reservation retry loop ended unexpectedly");
                });

                futures.add(future);
            }

            assertTrue(
                    ready.await(10, TimeUnit.SECONDS),
                    "Worker threads did not become ready"
            );

            start.countDown();

            int successfulReservations = 0;
            int rejectedReservations = 0;

            for (Future<Boolean> future : futures) {

                boolean successful =
                        future.get(90, TimeUnit.SECONDS);

                if (successful) {
                    successfulReservations++;
                } else {
                    rejectedReservations++;
                }
            }

            assertEquals(5, successfulReservations);
            assertEquals(15, rejectedReservations);

            assertEquals(
                    0,
                    redisInventoryService.getAvailableStock(productId)
            );

            assertEquals(
                    5L,
                    reservationRepository.countByProductIdAndStatuses(
                            productId,
                            List.of(ReservationStatus.RESERVED)
                    )
            );

            // Reservation creation does not deduct PostgreSQL stock yet.
            assertEquals(
                    initialStock,
                    productRepository.findById(productId)
                            .orElseThrow()
                            .getAvailableStock()
            );

        } finally {
            executor.shutdownNow();
        }
    }


    @Test
    void shouldConfirmReservationAndCreateOneOutboxEvent() {

        Long productId = createProduct(10);

        ReservationCreationResult creationResult =
                reservationService.createReservation(
                        new ReservationRequest(productId, 2),
                        UUID.randomUUID().toString()
                );

        String reservationId =
                creationResult.reservation().reservationId();

        OrderResponseDTO order =
                confirmationService.confirmReservation(reservationId);

        assertNotNull(order);
        assertNotNull(order.orderId());

        // PostgreSQL inventory is deducted during confirmation.
        assertEquals(
                8,
                productRepository.findById(productId)
                        .orElseThrow()
                        .getAvailableStock()
        );

        // The reservation must now be confirmed.
        InventoryReservation savedReservation =
                reservationRepository.findById(reservationId)
                        .orElseThrow();

        assertEquals(
                ReservationStatus.CONFIRMED,
                savedReservation.getStatus()
        );

        assertEquals(
                order.orderId(),
                savedReservation.getOrderId()
        );

        // Verify the transactional outbox record directly in PostgreSQL.
        Integer outboxEventCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM outbox_events
                WHERE aggregate_id = ?
                  AND event_type = 'ORDER_CREATED'
                """,
                Integer.class,
                order.orderId().toString()
        );

        assertEquals(1, outboxEventCount);

        // Repeating confirmation must return the same order.
        OrderResponseDTO repeatedOrder =
                confirmationService.confirmReservation(reservationId);

        assertEquals(
                order.orderId(),
                repeatedOrder.orderId()
        );

        // Repeated confirmation must not create another outbox event.
        Long repeatedOutboxCount = jdbcTemplate.queryForObject(
                """
                SELECT COUNT(*)
                FROM outbox_events
                WHERE aggregate_id = ?
                  AND event_type = 'ORDER_CREATED'
                """,
                Long.class,
                order.orderId().toString()
        );

        assertEquals(1L, repeatedOutboxCount);
    }

    @Test
    void shouldReleaseReservationWithoutDoubleRestoringInventory() {

        Long productId = createProduct(10);

        ReservationCreationResult result =
                reservationService.createReservation(
                        new ReservationRequest(productId, 3),
                        UUID.randomUUID().toString()
                );

        String reservationId =
                result.reservation().reservationId();

        assertEquals(
                7,
                redisInventoryService.getAvailableStock(productId)
        );

        // First release restores inventory.
        reservationService.releaseReservation(reservationId);

        assertEquals(
                10,
                redisInventoryService.getAvailableStock(productId)
        );

        // Second release must not restore the same quantity again.
        reservationService.releaseReservation(reservationId);

        assertEquals(
                10,
                redisInventoryService.getAvailableStock(productId)
        );

        InventoryReservation savedReservation =
                reservationRepository.findById(reservationId)
                        .orElseThrow();

        assertEquals(
                ReservationStatus.RELEASED,
                savedReservation.getStatus()
        );
    }
}
