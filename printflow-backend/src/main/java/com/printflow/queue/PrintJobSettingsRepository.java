package com.printflow.queue;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PrintJobSettingsRepository extends JpaRepository<PrintJobSettings, Long> {
    Optional<PrintJobSettings> findByJobIdAndShopId(Long jobId, Long shopId);
}
