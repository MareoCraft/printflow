package com.printflow.shop;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ShopPrintSettingsRepository extends JpaRepository<ShopPrintSettings, Long> {
    Optional<ShopPrintSettings> findByShopId(Long shopId);
}
