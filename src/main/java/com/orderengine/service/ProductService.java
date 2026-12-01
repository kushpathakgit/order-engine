package com.orderengine.service;

import com.orderengine.dto.ProductRequestDTO;
import com.orderengine.dto.ProductResponseDTO;
import com.orderengine.entity.Product;
import com.orderengine.exception.ResourceNotFoundException;
import com.orderengine.repository.ProductRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
public class ProductService {

    private static final Logger log =
            LoggerFactory.getLogger(ProductService.class);

    private final ProductRepository productRepository;
    private final RedisLockService redisLockService;
    private final ProductCacheService productCacheService;
    private final RedisInventoryService redisInventoryService;

    public ProductService(
            ProductRepository productRepository,
            RedisLockService redisLockService,
            ProductCacheService productCacheService,
            RedisInventoryService redisInventoryService) {
        this.productRepository = productRepository;
        this.redisLockService = redisLockService;
        this.productCacheService = productCacheService;
        this.redisInventoryService = redisInventoryService;
    }

    @Transactional
    public ProductResponseDTO createProduct(ProductRequestDTO request) {
        Product product = new Product();
        product.setName(request.name());
        product.setPrice(request.price());
        product.setAvailableStock(request.availableStock());

        Product savedProduct = productRepository.saveAndFlush(product);
        ProductResponseDTO response = ProductResponseDTO.from(savedProduct);

        // Initialize the Redis inventory only after PostgreSQL commits.
        // A failed Redis initialization is logged; the recovery endpoint can
        // reconstruct Redis from PostgreSQL later.
        Long productId = savedProduct.getId();
        Integer initialStock = savedProduct.getAvailableStock();

        TransactionSynchronizationManager.registerSynchronization(
                new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        try {
                            boolean initialized =
                                    redisInventoryService.initializeStock(
                                            productId, initialStock);

                            if (!initialized) {
                                log.warn(
                                        "Redis inventory key already existed for newly created product {}. "
                                                + "Run inventory reconciliation.",
                                        productId);
                            }
                        } catch (Exception ex) {
                            log.error(
                                    "Product {} was committed, but Redis inventory initialization failed. "
                                            + "Run inventory recovery.",
                                    productId,
                                    ex);
                        }
                    }
                }
        );

        return response;
    }

    @Transactional(readOnly = true)
    public List<ProductResponseDTO> getAllProducts() {
        return productRepository.findAll()
                .stream()
                .map(ProductResponseDTO::from)
                .toList();
    }

    public ProductResponseDTO getProductById(Long id) {
        Optional<ProductResponseDTO> cachedProduct = productCacheService.get(id);

        if (cachedProduct.isPresent()) {
            return cachedProduct.get();
        }

        String lockKey = "order-engine:lock:product:" + id;
        String lockToken = redisLockService.tryAcquire(
                lockKey, Duration.ofSeconds(10));

        if (lockToken != null) {
            try {
                cachedProduct = productCacheService.get(id);
                if (cachedProduct.isPresent()) {
                    return cachedProduct.get();
                }

                Product product = productRepository.findById(id)
                        .orElseThrow(() -> new ResourceNotFoundException(
                                "Product not found with id: " + id));

                ProductResponseDTO response = ProductResponseDTO.from(product);
                productCacheService.put(response);
                return response;
            } finally {
                redisLockService.release(lockKey, lockToken);
            }
        }

        for (int attempt = 0; attempt < 10; attempt++) {
            try {
                Thread.sleep(50);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                break;
            }

            cachedProduct = productCacheService.get(id);
            if (cachedProduct.isPresent()) {
                return cachedProduct.get();
            }
        }

        Product product = productRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found with id: " + id));

        return ProductResponseDTO.from(product);
    }

    @Transactional
    public ProductResponseDTO updateProduct(
            Long id,
            ProductRequestDTO request) {

        Product product = productRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found with id: " + id));

        // Direct stock edits would update PostgreSQL but leave Redis stale.
        // A dedicated coordinated stock-adjustment workflow must be used.
        if (!Objects.equals(
                request.availableStock(), product.getAvailableStock())) {
            throw new IllegalArgumentException(
                    "Direct stock changes are disabled. Use the coordinated "
                            + "inventory adjustment workflow.");
        }

        product.setName(request.name());
        product.setPrice(request.price());

        Product updatedProduct = productRepository.save(product);
        productCacheService.evictAfterCommit(id);

        return ProductResponseDTO.from(updatedProduct);
    }

    @Transactional
    public void deleteProduct(Long id) {
        Product product = productRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Product not found with id: " + id));

        productCacheService.evictAfterCommit(id);
        productRepository.delete(product);
    }

    @Transactional(readOnly = true)
    public Page<ProductResponseDTO> getAllProducts(int page, int size) {
        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by("id").ascending());

        return productRepository.findAll(pageable)
                .map(ProductResponseDTO::from);
    }
}
