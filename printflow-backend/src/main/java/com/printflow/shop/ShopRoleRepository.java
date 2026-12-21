package com.printflow.shop;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShopRoleRepository extends JpaRepository<ShopRole, Long> {
    List<ShopRole> findByShopId(Long shopId);
    Optional<ShopRole> findByShopIdAndCode(Long shopId, String code);
    Optional<ShopRole> findByIdAndShopId(Long id, Long shopId);
}
