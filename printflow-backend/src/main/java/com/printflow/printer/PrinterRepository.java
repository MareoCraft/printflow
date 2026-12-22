package com.printflow.printer;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PrinterRepository extends JpaRepository<Printer, Long> {
    List<Printer> findByShopIdOrderByPriorityAscIdAsc(Long shopId);
    List<Printer> findByShopIdAndEnabledTrueOrderByPreferredDescPriorityAscIdAsc(Long shopId);
    Optional<Printer> findByIdAndShopId(Long id, Long shopId);
    Optional<Printer> findByShopIdAndAgentIdAndSystemName(Long shopId, Long agentId, String systemName);
    long countByShopId(Long shopId);
    long countByShopIdAndStatus(Long shopId, String status);
}
