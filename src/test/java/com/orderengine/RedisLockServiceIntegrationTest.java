
package com.orderengine;

import com.orderengine.config.AbstractIntegrationTest;
import com.orderengine.service.RedisLockService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class RedisLockServiceIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private RedisLockService lockService;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Test
    void shouldAcquireLockAndRejectSecondOwner() {

        String lockKey = "test:lock:" + UUID.randomUUID();

        String firstToken = lockService.tryAcquire(
                lockKey,
                Duration.ofSeconds(30)
        );

        assertNotNull(firstToken);

        String secondToken = lockService.tryAcquire(
                lockKey,
                Duration.ofSeconds(30)
        );

        assertNull(secondToken);

        lockService.release(lockKey, firstToken);

        String thirdToken = lockService.tryAcquire(
                lockKey,
                Duration.ofSeconds(30)
        );

        assertNotNull(thirdToken);

        lockService.release(lockKey, thirdToken);
    }

    @Test
    void shouldNotReleaseLockOwnedByAnotherRequest() {

        String lockKey = "test:lock:" + UUID.randomUUID();

        String actualOwnerToken = UUID.randomUUID().toString();
        String incorrectToken = UUID.randomUUID().toString();

        redisTemplate.opsForValue().set(
                lockKey,
                actualOwnerToken,
                Duration.ofSeconds(30)
        );

        // A request with the wrong token must not delete the lock.
        lockService.release(lockKey, incorrectToken);

        assertEquals(
                actualOwnerToken,
                redisTemplate.opsForValue().get(lockKey)
        );

        // The actual owner can release it.
        lockService.release(lockKey, actualOwnerToken);

        assertNull(redisTemplate.opsForValue().get(lockKey));
    }
}
