package com.athena.eoffice.common.config;

import com.athena.eoffice.user.Role;
import com.athena.eoffice.user.User;
import com.athena.eoffice.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Creates seed / development users on application startup.
 *
 * Only runs in the "dev" profile — never in production.
 * Uses upsert semantics (skips creation if the email already exists).
 *
 * Seed credentials:
 * ┌─────────────────────────────┬──────────────────┬─────────────────┐
 * │ Email                       │ Password         │ Role            │
 * ├─────────────────────────────┼──────────────────┼─────────────────┤
 * │ admin@athena.dev            │ Admin@123        │ ADMIN           │
 * │ depthead@athena.dev         │ Admin@123        │ DEPARTMENT_HEAD │
 * │ teamhead@athena.dev         │ Admin@123        │ TEAM_HEAD       │
 * │ employee@athena.dev         │ Admin@123        │ EMPLOYEE        │
 * └─────────────────────────────┴──────────────────┴─────────────────┘
 */
@Slf4j
@Configuration
@Profile("dev")
@RequiredArgsConstructor
public class DataInitializer {

    private static final String DEFAULT_PASSWORD = "Admin@123";

    @Bean
    @org.springframework.core.annotation.Order(1)
    CommandLineRunner seedUsers(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        return args -> {
            seedUser(userRepository, passwordEncoder,
                    "admin@athena.dev", "Athena Admin", "GOV/ADM/001", Role.ADMIN);
            seedUser(userRepository, passwordEncoder,
                    "depthead@athena.dev", "Dept Head", "GOV/DH/001", Role.DEPARTMENT_HEAD);
            seedUser(userRepository, passwordEncoder,
                    "teamhead@athena.dev", "Team Head", "GOV/TH/001", Role.TEAM_HEAD);
            seedUser(userRepository, passwordEncoder,
                    "employee@athena.dev", "John Employee", "GOV/EMP/001", Role.EMPLOYEE);

            log.info("──────────────────────────────────────────────────");
            log.info("  Seed users ready (dev profile)");
            log.info("  Password for all:  {}", DEFAULT_PASSWORD);
            log.info("  admin@athena.dev       → ADMIN");
            log.info("  depthead@athena.dev    → DEPARTMENT_HEAD");
            log.info("  teamhead@athena.dev    → TEAM_HEAD");
            log.info("  employee@athena.dev    → EMPLOYEE");
            log.info("──────────────────────────────────────────────────");
        };
    }

    private void seedUser(UserRepository repo,
                          PasswordEncoder encoder,
                          String email,
                          String fullName,
                          String employeeId,
                          Role role) {
        if (repo.existsByEmail(email)) {
            log.debug("Seed user '{}' already exists — skipping", email);
            return;
        }
        User user = User.builder()
                .email(email)
                .fullName(fullName)
                .employeeId(employeeId)
                .passwordHash(encoder.encode(DEFAULT_PASSWORD))
                .role(role)
                .active(true)
                .build();
        repo.save(user);
        log.info("Created seed user: {} ({})", email, role);
    }
}
