package com.blockverify.config;

import com.blockverify.entity.Role;
import com.blockverify.entity.User;
import com.blockverify.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds a single default ADMIN account on startup when none exists and ADMIN_PASSWORD is configured.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AdminDataSeeder implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AdminProperties adminProperties;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.existsByRole(Role.ADMIN)) {
            return;
        }
        String rawPassword = adminProperties.getPassword();
        if (rawPassword == null || rawPassword.isBlank()) {
            log.warn("No ADMIN user exists and ADMIN_PASSWORD is not configured; skipping admin seeding.");
            return;
        }

        String normalizedEmail = adminProperties.getEmail().trim().toLowerCase();
        User admin = User.builder()
                .fullName(adminProperties.getFullName().trim())
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .role(Role.ADMIN)
                .enabled(Boolean.TRUE)
                .build();
        userRepository.save(admin);
        log.info("Seeded initial ADMIN account: {}", normalizedEmail);
    }
}
