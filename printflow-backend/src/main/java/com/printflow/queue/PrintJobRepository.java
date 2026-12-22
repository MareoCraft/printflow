package com.printflow.queue;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PrintJobRepository extends JpaRepository<PrintJob, Long> {
    Optional<PrintJob> findByQrSessionIdAndStatus(Long qrSessionId, String status);
    Optional<PrintJob> findByJobCodeAndShopId(String jobCode, Long shopId);
    Optional<PrintJob> findByIdAndShopId(Long id, Long shopId);
    List<PrintJob> findByShopIdOrderByCreatedAtDesc(Long shopId);
    long countByShopId(Long shopId);
    long countByShopIdAndStatus(Long shopId, String status);
    boolean existsByJobCode(String jobCode);
}
