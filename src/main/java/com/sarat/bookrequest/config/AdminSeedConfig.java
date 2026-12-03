package com.sarat.bookrequest.config;

import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Creates the first admin account on startup if none exists yet.
 * Credentials come from env vars (see application.properties); the admin
 * must change the password at first login.
 */
@Configuration
public class AdminSeedConfig {

    private static final Logger log = LoggerFactory.getLogger(AdminSeedConfig.class);

    @Bean
    public CommandLineRunner seedAdmin(AppUserRepository userRepository,
                                       PasswordEncoder passwordEncoder,
                                       @Value("${admin.login-id}") String loginId,
                                       @Value("${admin.password}") String password,
                                       @Value("${admin.name}") String name,
                                       @Value("${admin.email}") String email) {
        return args -> {
            if (userRepository.existsByRole(Role.ADMIN)) {
                return;
            }
            if (userRepository.existsByLoginId(loginId)) {
                log.warn("Admin seed skipped: loginId '{}' already exists but is not an ADMIN.", loginId);
                return;
            }
            AppUser admin = new AppUser(loginId, name, email,
                    passwordEncoder.encode(password), Role.ADMIN);
            admin.setEnabled(true);
            admin.setMustChangePassword(true);
            userRepository.save(admin);
            log.info("Seeded admin account with loginId '{}'. Change the password at first login.", loginId);
        };
    }
}
