package com.abs.app.infrastructure.persistence.jpa;

import com.abs.app.domain.entity.PaymentOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PaymentOrderJpaRepository extends JpaRepository<PaymentOrder, Long> {
    Optional<PaymentOrder> findByUser_UserIdAndIdempotencyKey(String userId, String idempotencyKey);
}
