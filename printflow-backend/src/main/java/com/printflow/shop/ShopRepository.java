package com.printflow.shop;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ShopRepository extends JpaRepository<Shop, Long> {
    boolean existsByEmailIgnoreCase(String email);
    boolean existsByShopCode(String shopCode);
    Optional<Shop> findByQrToken(String qrToken);
    Optional<Shop> findByShopCode(String shopCode);
    long countByStatus(String status);
}
