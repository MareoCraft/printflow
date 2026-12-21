package com.printflow.shop;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ShopPaymentConfigRepository extends JpaRepository<ShopPaymentConfig, Long> {
    Optional<ShopPaymentConfig> findByShopId(Long shopId);
}
