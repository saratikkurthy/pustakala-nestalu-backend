package com.sarat.bookrequest.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Makes users.email nullable so an admin can clear a user's email from
 * the Edit User form (blank email means "no email on file"). The column
 * was created NOT NULL and ddl-auto=update never drops a NOT NULL
 * constraint, so this runner drops it at startup. Dropping NOT NULL on
 * an already-nullable column is a no-op in PostgreSQL, so this is
 * idempotent and safe to run at every startup. Failures are logged,
 * never fatal. (Mirror of RoleCheckConstraintFix.)
 */
@Component
public class UserEmailNullableFix implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(UserEmailNullableFix.class);

    private final JdbcTemplate jdbc;

    public UserEmailNullableFix(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(String... args) {
        try {
            jdbc.execute("ALTER TABLE users ALTER COLUMN email DROP NOT NULL");
            log.info("users.email NOT NULL dropped (email is now optional).");
        } catch (Exception e) {
            log.warn("users.email nullable fix skipped: {}", e.getMessage());
        }
    }
}
