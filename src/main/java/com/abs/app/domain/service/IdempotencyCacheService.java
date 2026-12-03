package com.abs.app.domain.service;

import java.util.Optional;

public interface IdempotencyCacheService {

    Optional<String> getCachedResponse(String userId, String idempotencyKey);

    void cacheResponse(String userId, String idempotencyKey, String responseJson);
}
