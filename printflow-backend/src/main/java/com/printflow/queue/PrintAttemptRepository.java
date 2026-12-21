package com.printflow.queue;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PrintAttemptRepository extends JpaRepository<PrintAttempt, Long> {
    List<PrintAttempt> findByJobIdAndShopIdOrderByAttemptNumberAsc(Long jobId, Long shopId);
    Optional<PrintAttempt> findTopByJobIdAndShopIdOrderByAttemptNumberDesc(Long jobId, Long shopId);
}
