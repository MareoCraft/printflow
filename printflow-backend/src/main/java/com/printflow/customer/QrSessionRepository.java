package com.printflow.customer;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface QrSessionRepository extends JpaRepository<QrSession, Long> {
    Optional<QrSession> findBySessionToken(String sessionToken);
}
