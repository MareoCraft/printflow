package com.printflow.shop;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ShopUserRepository extends JpaRepository<ShopUser, Long> {
    Optional<ShopUser> findByEmailIgnoreCase(String email);
    boolean existsByEmailIgnoreCase(String email);
    List<ShopUser> findByShopId(Long shopId);
    Optional<ShopUser> findByIdAndShopId(Long id, Long shopId);
}
