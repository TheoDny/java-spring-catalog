package com.catalog.identity;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.config.AppProperties;

@Component
@Order(0)
public class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AccountRepository accounts;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties properties;

    public AdminBootstrap(@Lazy AccountRepository accounts, PasswordEncoder passwordEncoder, AppProperties properties) {
        this.accounts = accounts;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        ensureAdmin();
    }

    /**
     * Creates the bootstrap Admin when none exists. Used on startup and after a demo reset.
     */
    public void ensureAdmin() {
        String email = properties.admin().email();
        String password = properties.admin().password();
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            return;
        }
        if (accounts.findByEmailIgnoreCase(email).isPresent()) {
            return;
        }
        boolean adminExists = accounts.findAll().stream().anyMatch(a -> a.getRole() == AccountRole.ADMIN);
        if (adminExists) {
            return;
        }
        Account admin = new Account();
        admin.setEmail(email.trim());
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setFirstName("Admin");
        admin.setLastName("User");
        admin.setRole(AccountRole.ADMIN);
        accounts.save(admin);
        log.info("Seeded Admin account {}", email);
    }
}
