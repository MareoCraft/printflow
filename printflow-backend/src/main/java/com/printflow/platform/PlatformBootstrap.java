package com.printflow.platform;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Optionally seeds an initial Platform Super Admin from environment variables on first startup.
 * No hardcoded admin passwords exist in source code.
 */
@Component
public class PlatformBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PlatformBootstrap.class);

    private final PlatformAdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${printflow.bootstrap.super-admin-email:}")
    private String superAdminEmail;

    @Value("${printflow.bootstrap.super-admin-password:}")
    private String superAdminPassword;

    @Value("${printflow.bootstrap.super-admin-name:Platform Super Admin}")
    private String superAdminName;

    public PlatformBootstrap(PlatformAdminRepository adminRepository, PasswordEncoder passwordEncoder) {
        this.adminRepository = adminRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (superAdminEmail == null || superAdminEmail.isBlank()
                || superAdminPassword == null || superAdminPassword.isBlank()) {
            return;
        }
        String email = superAdminEmail.trim().toLowerCase();
        if (adminRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        PlatformAdmin admin = new PlatformAdmin();
        admin.setEmail(email);
        admin.setPasswordHash(passwordEncoder.encode(superAdminPassword));
        admin.setFullName(superAdminName);
        admin.setRoleLevel("SUPER_ADMIN");
        admin.setActive(true);
        adminRepository.save(admin);
        log.info("Bootstrapped initial Platform Super Admin account: {}", email);
    }
}
