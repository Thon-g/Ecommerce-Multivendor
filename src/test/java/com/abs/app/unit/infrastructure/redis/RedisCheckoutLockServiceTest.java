package com.abs.app.unit.infrastructure.redis;

import com.abs.app.infrastructure.redis.RedisCheckoutLockService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.util.Collections;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RedisCheckoutLockServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private DefaultRedisScript<Long> releaseLockScript;

    @InjectMocks
    private RedisCheckoutLockService redisCheckoutLockService;

    @Test
    void tryLockUserCheckout_WhenAcquired_ShouldReturnTokenAndSetTtl() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq("lock:checkout:user:user-1"), anyString(), eq(30L), eq(TimeUnit.SECONDS)))
                .thenReturn(Boolean.TRUE);

        String token = redisCheckoutLockService.tryLockUserCheckout("user-1");

        assertNotNull(token);
        assertFalse(token.isBlank());
        assertNotEquals("REDIS_UNAVAILABLE", token);
    }

    @Test
    void tryLockUserCheckout_WhenAlreadyLocked_ShouldReturnNull() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(eq("lock:checkout:user:user-1"), anyString(), eq(30L), eq(TimeUnit.SECONDS)))
                .thenReturn(Boolean.FALSE);

        String token = redisCheckoutLockService.tryLockUserCheckout("user-1");

        assertNull(token);
    }

    @Test
    void tryLockUserCheckout_WhenRedisDown_ShouldFallbackGracefully() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), anyString(), anyLong(), any(TimeUnit.class)))
                .thenThrow(new RedisConnectionFailureException("Redis connection refused"));

        String token = redisCheckoutLockService.tryLockUserCheckout("user-1");

        assertEquals("REDIS_UNAVAILABLE", token);
    }

    @Test
    void releaseUserCheckoutLock_WithValidToken_ShouldExecuteLuaScript() {
        redisCheckoutLockService.releaseUserCheckoutLock("user-1", "token-123");

        verify(redisTemplate).execute(
                releaseLockScript,
                Collections.singletonList("lock:checkout:user:user-1"),
                "token-123"
        );
    }

    @Test
    void releaseUserCheckoutLock_WithFallbackOrNullToken_ShouldNotTouchRedis() {
        redisCheckoutLockService.releaseUserCheckoutLock("user-1", "REDIS_UNAVAILABLE");
        redisCheckoutLockService.releaseUserCheckoutLock("user-1", null);
        redisCheckoutLockService.releaseUserCheckoutLock(null, "token-123");

        verifyNoInteractions(redisTemplate);
    }
}
