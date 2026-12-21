package com.printflow.notification;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findTop50ByShopIdOrderByCreatedAtDesc(Long shopId);
    Optional<Notification> findByIdAndShopId(Long id, Long shopId);
    long countByShopIdAndReadFalse(Long shopId);
}
