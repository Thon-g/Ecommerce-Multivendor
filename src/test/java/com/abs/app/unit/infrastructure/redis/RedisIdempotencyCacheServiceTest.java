package com.abs.app.unit.infrastructure.redis;

import com.abs.app.infrastructure.redis.RedisIdempotencyCacheService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RedisIdempotencyCacheServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private RedisIdempotencyCacheService redisIdempotencyCacheService;

    @Test
    void getCachedResponse_WhenPresent_ShouldReturnJson() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("idempotency:checkout:user-1:key-1")).thenReturn("{\"id\":1}");

        Optional<String> result = redisIdempotencyCacheService.getCachedResponse("user-1", "key-1");

        assertTrue(result.isPresent());
        assertEquals("{\"id\":1}", result.get());
    }

    @Test
    void getCachedResponse_WhenRedisThrows_ShouldReturnEmptyGracefully() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("idempotency:checkout:user-1:key-1"))
                .thenThrow(new RedisConnectionFailureException("Redis connection failed"));

        Optional<String> result = redisIdempotencyCacheService.getCachedResponse("user-1", "key-1");

        assertTrue(result.isEmpty());
    }

    @Test
    void cacheResponse_WhenValid_ShouldSetWith24HourTtl() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        redisIdempotencyCacheService.cacheResponse("user-1", "key-1", "{\"id\":99}");

        verify(valueOperations).set("idempotency:checkout:user-1:key-1", "{\"id\":99}", 24L, TimeUnit.HOURS);
    }

    @Test
    void cacheResponse_WhenInvalidInput_ShouldSkipRedis() {
        redisIdempotencyCacheService.cacheResponse(" ", "key-1", "{\"id\":99}");
        redisIdempotencyCacheService.cacheResponse("user-1", "", "{\"id\":99}");
        redisIdempotencyCacheService.cacheResponse("user-1", "key-1", "  ");

        verifyNoInteractions(redisTemplate);
    }
}
