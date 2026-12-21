package com.printflow.shop;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ShopPermissionRepository extends JpaRepository<ShopPermission, Long> {
    List<ShopPermission> findByCodeIn(Collection<String> codes);
}
