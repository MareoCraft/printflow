package com.printflow.queue;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PrintJobFileRepository extends JpaRepository<PrintJobFile, Long> {
    List<PrintJobFile> findByJobIdAndShopIdAndDeletedAtIsNull(Long jobId, Long shopId);
    Optional<PrintJobFile> findByIdAndJobIdAndShopIdAndDeletedAtIsNull(Long id, Long jobId, Long shopId);
    Optional<PrintJobFile> findByIdAndShopIdAndDeletedAtIsNull(Long id, Long shopId);
    List<PrintJobFile> findByDeletedAtIsNull();
}
