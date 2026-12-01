
package com.orderengine.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RedisLockServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Test
    void shouldAcquireLockWhenRedisGrantsIt() {

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        when(valueOperations.setIfAbsent(
                eq("test:lock"),
                anyString(),
                eq(Duration.ofSeconds(30))
        )).thenReturn(true);

        RedisLockService lockService = new RedisLockService(redisTemplate);

        String token = lockService.tryAcquire(
                "test:lock",
                Duration.ofSeconds(30)
        );

        assertNotNull(token);
        assertDoesNotThrow(() -> UUID.fromString(token));

        verify(valueOperations).setIfAbsent(
                eq("test:lock"),
                eq(token),
                eq(Duration.ofSeconds(30))
        );
    }

    @Test
    void shouldReturnNullWhenAnotherRequestAlreadyOwnsLock() {

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        when(valueOperations.setIfAbsent(
                eq("test:lock"),
                anyString(),
                any(Duration.class)
        )).thenReturn(false);

        RedisLockService lockService = new RedisLockService(redisTemplate);

        String token = lockService.tryAcquire(
                "test:lock",
                Duration.ofSeconds(30)
        );

        assertNull(token);
    }

    @Test
    void shouldReturnNullWhenRedisConnectionFails() {

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        when(valueOperations.setIfAbsent(
                eq("test:lock"),
                anyString(),
                any(Duration.class)
        )).thenThrow(
                new RedisConnectionFailureException("Redis is unavailable")
        );

        RedisLockService lockService = new RedisLockService(redisTemplate);

        String token = lockService.tryAcquire(
                "test:lock",
                Duration.ofSeconds(30)
        );

        assertNull(token);
    }

    @Test
    void shouldNotCallRedisWhenReleaseTokenIsNull() {

        RedisLockService lockService = new RedisLockService(redisTemplate);

        lockService.release("test:lock", null);

        verifyNoInteractions(redisTemplate);
    }
}
