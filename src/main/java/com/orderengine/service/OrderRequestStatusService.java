package com.orderengine.service;

import com.orderengine.dto.OrderRequestStatusDTO;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;

@Service
public class OrderRequestStatusService {

    private static final Duration STATUS_TTL = Duration.ofMinutes(10);

    private static final String KEY_PREFIX = "order:status:";

    private final StringRedisTemplate redisTemplate;

    public OrderRequestStatusService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    private String getKey(String requestId) {
        return KEY_PREFIX + requestId;
    }

    public void markPending(String requestId) {

        String key = getKey(requestId);

        redisTemplate.opsForHash().putAll(
                key,
                Map.of(
                        "status", "PENDING",
                        "orderId", ""
                )
        );

        redisTemplate.expire(key, STATUS_TTL);
    }

    public void markCompleted(String requestId, Long orderId) {

        String key = getKey(requestId);

        redisTemplate.opsForHash().putAll(
                key,
                Map.of(
                        "status", "COMPLETED",
                        "orderId", orderId.toString()
                )
        );

        redisTemplate.expire(key, STATUS_TTL);
    }

    public void markFailed(String requestId) {

        String key = getKey(requestId);

        redisTemplate.opsForHash().putAll(
                key,
                Map.of(
                        "status", "FAILED",
                        "orderId", ""
                )
        );

        redisTemplate.expire(key, STATUS_TTL);
    }

    public OrderRequestStatusDTO getStatus(String requestId) {

        String key = getKey(requestId);

        Map<Object, Object> values =
                redisTemplate.opsForHash().entries(key);

        if (values.isEmpty()) {
            return null;
        }

        String status = (String) values.get("status");
        String orderIdValue = (String) values.get("orderId");

        Long orderId = null;

        if (orderIdValue != null && !orderIdValue.isBlank()) {
            orderId = Long.parseLong(orderIdValue);
        }

        return new OrderRequestStatusDTO(
                requestId,
                status,
                orderId
        );
    }
}