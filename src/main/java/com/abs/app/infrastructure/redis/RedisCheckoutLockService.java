package com.abs.app.infrastructure.redis;

import com.abs.app.domain.service.CheckoutLockService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class RedisCheckoutLockService implements CheckoutLockService {

    private static final String LOCK_KEY_PREFIX = "lock:checkout:user:";
    private static final long LOCK_TTL_SECONDS = 30L;
    private static final String FALLBACK_BYPASS_TOKEN = "REDIS_UNAVAILABLE";

    private final StringRedisTemplate redisTemplate;
    private final DefaultRedisScript<Long> releaseLockScript;

    @Override
    public String tryLockUserCheckout(String userId) {
        if (userId == null || userId.isBlank()) {
            return FALLBACK_BYPASS_TOKEN;
        }

        String key = buildKey(userId);
        String token = UUID.randomUUID().toString();
        try {
            Boolean acquired = redisTemplate.opsForValue().setIfAbsent(key, token, LOCK_TTL_SECONDS, TimeUnit.SECONDS);
            return Boolean.TRUE.equals(acquired) ? token : null;
        } catch (Exception e) {
            log.warn("Redis checkout lock unavailable for userId={}, falling back to DB row lock: {}", userId, e.getMessage());
            return FALLBACK_BYPASS_TOKEN;
        }
    }

    @Override
    public void releaseUserCheckoutLock(String userId, String lockToken) {
        if (userId == null || lockToken == null || FALLBACK_BYPASS_TOKEN.equals(lockToken)) {
            return;
        }

        try {
            redisTemplate.execute(releaseLockScript, Collections.singletonList(buildKey(userId)), lockToken);
        } catch (Exception e) {
            log.warn("Failed to release Redis checkout lock for userId={}: {}", userId, e.getMessage());
        }
    }

    private String buildKey(String userId) {
        return LOCK_KEY_PREFIX + userId.trim();
    }
}
