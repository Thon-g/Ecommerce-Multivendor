package com.abs.app.infrastructure.redis;

import com.abs.app.domain.service.IdempotencyCacheService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class RedisIdempotencyCacheService implements IdempotencyCacheService {

    private static final String KEY_PREFIX = "idempotency:checkout:";
    private static final long TTL_HOURS = 24L;

    private final StringRedisTemplate redisTemplate;

    @Override
    public Optional<String> getCachedResponse(String userId, String idempotencyKey) {
        if (isInvalid(userId, idempotencyKey)) {
            return Optional.empty();
        }
        try {
            String value = redisTemplate.opsForValue().get(buildKey(userId, idempotencyKey));
            return Optional.ofNullable(value);
        } catch (Exception e) {
            log.warn("Failed to read idempotency cache from Redis for userId={}: {}", userId, e.getMessage());
            return Optional.empty();
        }
    }

    @Override
    public void cacheResponse(String userId, String idempotencyKey, String responseJson) {
        if (isInvalid(userId, idempotencyKey) || responseJson == null || responseJson.isBlank()) {
            return;
        }
        try {
            redisTemplate.opsForValue().set(buildKey(userId, idempotencyKey), responseJson, TTL_HOURS, TimeUnit.HOURS);
        } catch (Exception e) {
            log.warn("Failed to write idempotency cache to Redis for userId={}: {}", userId, e.getMessage());
        }
    }

    private boolean isInvalid(String userId, String idempotencyKey) {
        return userId == null || userId.isBlank() || idempotencyKey == null || idempotencyKey.isBlank();
    }

    private String buildKey(String userId, String idempotencyKey) {
        return KEY_PREFIX + userId.trim() + ":" + idempotencyKey.trim();
    }
}
