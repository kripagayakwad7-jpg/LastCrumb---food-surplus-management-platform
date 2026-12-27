package com.lastcrumb.auth.service;

import com.lastcrumb.auth.entity.User;
import com.lastcrumb.auth.entity.UserRole;
import com.lastcrumb.auth.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * One-time local/initial admin setup driven purely by environment variables.
 * Does nothing unless both ADMIN_EMAIL and ADMIN_PASSWORD are provided.
 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrapRunner.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;

    public AdminBootstrapRunner(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${lastcrumb.bootstrap.admin.email:}") String adminEmail,
            @Value("${lastcrumb.bootstrap.admin.password:}") String adminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (adminEmail == null || adminEmail.isBlank() || adminPassword == null || adminPassword.isBlank()) {
            return;
        }
        if (adminPassword.length() < 8 || adminPassword.length() > 72) {
            throw new IllegalStateException("ADMIN_PASSWORD must be 8 to 72 characters");
        }

        String normalizedEmail = User.normalizeEmail(adminEmail);
        if (userRepository.existsByEmail(normalizedEmail)) {
            log.info("Admin bootstrap skipped: account already exists for email={}", normalizedEmail);
            return;
        }

        User admin = new User(normalizedEmail, passwordEncoder.encode(adminPassword), null, UserRole.ADMIN);
        userRepository.save(admin);
        log.info("Bootstrapped ADMIN account for email={}", normalizedEmail);
    }
}
