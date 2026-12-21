package com.printflow.agent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PrintAgentRepository extends JpaRepository<PrintAgent, Long> {
    List<PrintAgent> findByShopIdOrderByIdAsc(Long shopId);
    Optional<PrintAgent> findByIdAndShopId(Long id, Long shopId);
    Optional<PrintAgent> findByAgentCodeAndActiveTrue(String agentCode);
    boolean existsByAgentCode(String agentCode);
}
