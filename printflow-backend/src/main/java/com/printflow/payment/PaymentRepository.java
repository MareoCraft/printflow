package com.printflow.payment;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
    List<Payment> findByShopIdOrderByCreatedAtDesc(Long shopId);
    List<Payment> findByJobIdAndShopId(Long jobId, Long shopId);

    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.shopId = :shopId AND p.status = 'PAID'")
    BigDecimal sumPaidAmountByShopId(@Param("shopId") Long shopId);

    @Query("SELECT p.paymentMethod, COALESCE(SUM(p.amount), 0) FROM Payment p WHERE p.shopId = :shopId AND p.status = 'PAID' GROUP BY p.paymentMethod")
    List<Object[]> sumPaidAmountGroupedByMethod(@Param("shopId") Long shopId);
}
