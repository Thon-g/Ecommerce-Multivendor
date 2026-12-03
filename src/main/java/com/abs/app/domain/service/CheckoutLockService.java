package com.abs.app.domain.service;

public interface CheckoutLockService {

    /**
     * Attempts to acquire an exclusive lock for a user's checkout flow.
     *
     * @return a lock token (or fallback token when lock backend is unavailable),
     *         or {@code null} if another checkout request for this user is already in progress.
     */
    String tryLockUserCheckout(String userId);

    void releaseUserCheckoutLock(String userId, String lockToken);
}
