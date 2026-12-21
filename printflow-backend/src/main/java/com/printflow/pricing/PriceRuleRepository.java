package com.printflow.pricing;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PriceRuleRepository extends JpaRepository<PriceRule, Long> {
    List<PriceRule> findByShopId(Long shopId);
    List<PriceRule> findByShopIdAndActiveTrue(Long shopId);
    Optional<PriceRule> findByIdAndShopId(Long id, Long shopId);
}
