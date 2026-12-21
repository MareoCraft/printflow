package com.printflow.payment;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
    List<Payment> findByShopIdOrderByCreatedAtDesc(Long shopId);
    List<Payment> findByJobIdAndShopId(Long jobId, Long shopId);
}
