package com.printflow.shop;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ShopLocationRepository extends JpaRepository<ShopLocation, Long> {
    Optional<ShopLocation> findByShopId(Long shopId);
}
