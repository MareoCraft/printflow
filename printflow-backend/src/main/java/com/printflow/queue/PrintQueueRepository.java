package com.printflow.queue;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PrintQueueRepository extends JpaRepository<PrintQueueItem, Long> {
    Optional<PrintQueueItem> findByJobIdAndShopId(Long jobId, Long shopId);
    List<PrintQueueItem> findByShopIdOrderByPriorityAscCreatedAtAsc(Long shopId);
    List<PrintQueueItem> findByShopIdAndQueueStatusOrderByPriorityAscCreatedAtAsc(Long shopId, String status);
    boolean existsByPrinterIdAndQueueStatus(Long printerId, String status);
}
